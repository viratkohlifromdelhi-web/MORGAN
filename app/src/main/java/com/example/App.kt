package com.example

import android.app.ActivityManager
import android.app.Application
import android.os.Build
import android.os.Process
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.example.data.AppNotificationManager
import com.example.data.FeedbackManager
import com.example.data.FirebaseProvider
import com.example.data.VoiceCallManager
import com.example.ludo.LudoBoardThemePrefs
import com.example.ui.components.MorganGifImageLoader

/**
 * Lightweight Application entry point.
 * Does ZERO heavy work or Firebase calls on startup—only binds context, registers the
 * shared GIF-enabled Coil ImageLoader, warms up SoundPool/VibratorManager feedback on IO,
 * and installs a MIUI-proof UncaughtExceptionHandler.
 */
class App : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        if (isCrashProcess()) return

        installCrashHandler()
        runCatching { FirebaseProvider.bindContext(this) }
        runCatching { AppNotificationManager.init(this) }
        runCatching { LudoBoardThemePrefs.init(this) }

        // Defer audio SoundPool + Agora Voice SDK warm-up off the UI thread so cold launch paints frame 1 instantly
        Thread {
            runCatching { FeedbackManager.init(applicationContext) }
            runCatching { VoiceCallManager.init(applicationContext) }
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
