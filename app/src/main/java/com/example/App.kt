package com.example

import android.app.ActivityManager
import android.app.Application
import android.content.Intent
import android.os.Build
import android.os.Process
import android.util.Log
import com.example.data.FirebaseProvider
import kotlin.system.exitProcess

/**
 * Lightweight Application entry point.
 * Does ZERO heavy work or Firebase calls on startup—only binds context and installs
 * a crash-safe global UncaughtExceptionHandler that routes fatal errors to CrashActivity
 * in the isolated ":crash" process.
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
                val intent = Intent(this, CrashActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TASK or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION
                    )
                    putExtra(CrashActivity.EXTRA_ERROR_TITLE, throwable::class.java.simpleName)
                    putExtra(
                        CrashActivity.EXTRA_ERROR_SUMMARY,
                        throwable.localizedMessage ?: "Uncaught exception on ${thread.name}"
                    )
                    putExtra(CrashActivity.EXTRA_STACK_TRACE, Log.getStackTraceString(throwable))
                }
                startActivity(intent)
            } catch (launchErr: Throwable) {
                Log.e(TAG, "Failed to launch CrashActivity", launchErr)
                previousHandler?.uncaughtException(thread, throwable)
                return@setDefaultUncaughtExceptionHandler
            }

            Process.killProcess(Process.myPid())
            exitProcess(10)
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
