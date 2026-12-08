package com.example

import android.content.Context
import android.os.Build
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SavedCrashReport(
    val title: String,
    val summary: String,
    val stackTrace: String,
    val timestamp: String
)

/**
 * Synchronous SharedPreferences crash store ("morgan_crash") using .commit() so fatal startup
 * stack traces are persisted immediately before process death—even on MIUI / HyperOS devices
 * that block launching a separate CrashActivity from an UncaughtExceptionHandler.
 */
object CrashStore {
    private const val PREFS_NAME = "morgan_crash"
    private const val KEY_TITLE = "crash_title"
    private const val KEY_SUMMARY = "crash_summary"
    private const val KEY_TRACE = "crash_trace"
    private const val KEY_TIME = "crash_time"
    private const val TAG = "CrashStore"

    fun saveCrash(context: Context, threadName: String, throwable: Throwable) {
        try {
            val title = throwable::class.java.simpleName.ifBlank { "FatalError" }
            val summary = throwable.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Uncaught exception on thread $threadName"
            val timeStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val header = buildString {
                appendLine("=== MORGAN CRASH REPORT ===")
                appendLine("Time: $timeStr")
                appendLine("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
                appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                appendLine("Thread: $threadName")
                appendLine("Error: $title — $summary")
                appendLine("===========================")
                appendLine()
                append(Log.getStackTraceString(throwable))
            }
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_TITLE, title)
                .putString(KEY_SUMMARY, summary)
                .putString(KEY_TRACE, header)
                .putString(KEY_TIME, timeStr)
                .commit()
        } catch (err: Throwable) {
            Log.e(TAG, "Failed to persist crash trace", err)
        }
    }

    fun readCrash(context: Context): SavedCrashReport? {
        return try {
            val prefs = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val trace = prefs.getString(KEY_TRACE, null) ?: return null
            if (trace.isBlank()) return null
            SavedCrashReport(
                title = prefs.getString(KEY_TITLE, "Startup Error") ?: "Startup Error",
                summary = prefs.getString(KEY_SUMMARY, "Morgan hit a fatal error on the previous launch.") ?: "",
                stackTrace = trace,
                timestamp = prefs.getString(KEY_TIME, "") ?: ""
            )
        } catch (err: Throwable) {
            Log.e(TAG, "Failed to read crash trace", err)
            null
        }
    }

    fun clearCrash(context: Context) {
        try {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .commit()
        } catch (err: Throwable) {
            Log.e(TAG, "Failed to clear crash trace", err)
        }
    }
}
