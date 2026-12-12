package com.example

import android.app.ActivityManager
import android.app.Application
import android.os.Build
import android.os.Process
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.example.data.AppNotificationManager
import com.example.data.AppPreloader
import com.example.data.AssetVaultManager
import com.example.data.FeedbackManager
import com.example.data.FirebaseProvider
import com.example.data.MorganLiveSyncService
import com.example.data.NetworkMonitor
import com.example.data.VoiceCallManager
import com.example.ludo.LudoBoardThemePrefs
import com.example.ui.components.MorganGifImageLoader

/**
 * Lightweight Application entry point.
 * Does ZERO blocking disk I/O or Firebase network calls on the Main thread:
 * - Registers [NetworkMonitor] and shared 250 MB permanent Coil [ImageLoaderFactory]
 * - Kicks off parallel background cold-start snapshot hydration ([AppPreloader.hydrateFromDiskAsync]),
 *   [AssetVaultManager], [FeedbackManager] 48 kHz audio vault, and [VoiceCallManager] off the UI thread
 *   so frame 0 renders immediately and cached Chats/Profile/Messages populate in milliseconds.
 */
class App : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        if (isCrashProcess()) return

        installCrashHandler()
        runCatching { FirebaseProvider.bindContext(this) }
        runCatching { NetworkMonitor.init(this) }
        runCatching { AppNotificationManager.init(this) }
        runCatching { LudoBoardThemePrefs.init(this) }

        // Kick off non-blocking IO cold-start hydration & asset vault warm-up BEFORE Activity frame 0
        Thread {
            val appCtx = applicationContext
            runCatching {
                val savedUid = MorganLiveSyncService.getSavedUid(appCtx)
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
