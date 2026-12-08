package com.example

import android.app.ActivityManager
import android.app.Application
import android.os.Build
import android.os.Process
import android.util.Log
import com.example.data.FirebaseProvider

/**
 * Lightweight Application entry point.
 * Does ZERO heavy work or Firebase calls on startup—only binds context and installs
 * a MIUI-proof UncaughtExceptionHandler that synchronously persists stack traces to
 * SharedPreferences ("morgan_crash") before delegating to the default system handler.
 */
class App : Application() {

    override fun onCreate() {
        super.onCreate()
        if (isCrashProcess()) return

        FirebaseProvider.bindContext(this)
        installCrashHandler()
    }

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
