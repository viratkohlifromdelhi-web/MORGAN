package com.example.data

import android.content.Context

/**
 * Lightweight active-UID persistence & background sync coordinator.
 *
 * Replaces the legacy always-on foreground service so Morgan never pins a persistent
 * "running live" notification in the Android shade. Closed-app delivery and double-tick
 * receipts are handled cleanly by [MorganFirebaseMessagingService] (FCM push),
 * [BackgroundDeliveryWorker] (WorkManager), and [MorganSyncWatchdogJobService] (non-FGS sweep).
 */
object MorganLiveSyncService {
    private const val PREFS_NAME = "morgan_live_sync_prefs"
    private const val KEY_ACTIVE_UID = "active_uid"

    @Volatile
    var isRunning: Boolean = false
        private set

    fun saveActiveUid(context: Context, uid: String) {
        if (uid.isBlank()) return
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACTIVE_UID, uid)
            .apply()
    }

    fun getSavedUid(context: Context): String? {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ACTIVE_UID, null)
            ?.takeIf { it.isNotBlank() }
    }

    fun clearActiveUid(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_ACTIVE_UID)
            .apply()
    }

    /**
     * Persists the active user UID for FCM/WorkManager closed-app sweeps and ensures
     * any legacy persistent foreground notification is cancelled.
     */
    fun start(context: Context, uid: String) {
        val appCtx = context.applicationContext
        if (uid.isBlank()) return
        saveActiveUid(appCtx, uid)
        isRunning = false
        AppNotificationManager.cancelLiveSyncNotification(appCtx)
        MorganSyncWatchdogJobService.schedule(appCtx)
    }

    /**
     * Clears background sync state on sign-out and cancels periodic watchdog jobs.
     */
    fun stop(context: Context, clearSavedUser: Boolean = false) {
        val appCtx = context.applicationContext
        if (clearSavedUser) {
            clearActiveUid(appCtx)
            MorganSyncWatchdogJobService.cancel(appCtx)
        }
        isRunning = false
        AppNotificationManager.cancelLiveSyncNotification(appCtx)
    }
}
