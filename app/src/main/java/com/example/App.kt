package com.example

import android.app.ActivityManager
import android.app.Application
import android.os.Build
import android.os.Process
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.example.data.AppLifecycleTracker
import com.example.data.AppNotificationManager
import com.example.data.AppPreloader
import com.example.data.AssetVaultManager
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
 * Cold-start safe Application entry point.
 *
 * Guarantees that even when Android wakes a completely killed process solely for FCM
 * (`MainActivity` never runs):
 * - Firebase + named Firestore DB (`ai-studio-android-morgan-37aecb25-386b-481c-959f-ce91c61aed81`)
 *   are initialized cleanly via [FirebaseProvider.ensureInitialized].
 * - All high-importance NotificationChannels (`morgan_chat_alerts_v2`, `morgan_ludo_requests`)
 *   exist BEFORE `MorganFirebaseMessagingService` posts any alert.
 * - [AppLifecycleTracker] observes [androidx.lifecycle.ProcessLifecycleOwner] accurately.
 * - Offline -> Online recovery triggers a lightweight catch-up undelivered double-tick sweep.
 */
class App : Application(), ImageLoaderFactory {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        if (isCrashProcess()) return

        installCrashHandler()
        runCatching { FirebaseProvider.ensureInitialized(this) }
        runCatching { PushDispatcher.bindContext(this) }
        runCatching { FirebaseMessaging.getInstance().isAutoInitEnabled = true }
        runCatching { AppLifecycleTracker.init() }
        runCatching { NetworkMonitor.init(this) }
        runCatching { AppNotificationManager.init(this) }
        runCatching { LudoBoardThemePrefs.init(this) }

        // Observe offline -> online transitions to run a lightweight catch-up undelivered double-tick sweep
        appScope.launch {
            var wasOffline = !NetworkMonitor.isOnline.value
            NetworkMonitor.isOnline
                .drop(1)
                .collect { online ->
                    if (online && wasOffline) {
                        val uid = FirebaseProvider.getAuth(applicationContext).getOrNull()?.currentUser?.uid
                            ?: PushDiagnosticsStore.getSavedUid(applicationContext)
                            ?: MorganLiveSyncService.getSavedUid(applicationContext)
                        if (!uid.isNullOrBlank()) {
                            runCatching {
                                NotificationWatcher.runOneShotBackgroundSweep(applicationContext, uid)
                            }
                        }
                    }
                    wasOffline = !online
                }
        }

        // Kick off non-blocking IO cold-start hydration & asset vault warm-up BEFORE Activity frame 0
        Thread {
            val appCtx = applicationContext
            runCatching {
                val savedUid = PushDiagnosticsStore.getSavedUid(appCtx)
                    ?: MorganLiveSyncService.getSavedUid(appCtx)
                if (!savedUid.isNullOrBlank()) {
                    AppPreloader.hydrateFromDiskAsync(appCtx, savedUid)
                }
            }
            runCatching { AssetVaultManager.ensureVaultReady(appCtx) }
            runCatching { FeedbackManager.init(appCtx) }
            runCatching { VoiceCallManager.init(appCtx) }
        }.apply {
            name = "morgan-bg-warmup"
            isDaemon = true
            start()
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
    }
}
