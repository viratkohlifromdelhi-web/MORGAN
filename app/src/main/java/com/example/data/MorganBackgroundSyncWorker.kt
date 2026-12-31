package com.example.data

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.ui.components.MorganGifImageLoader
import com.example.ui.components.MorganImageRequests
import com.google.firebase.firestore.Source
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/**
 * Invisible, battery-friendly periodic background cache refresher (15-min interval via WorkManager).
 *
 * Strictly silent:
 * - NEVER calls `setForeground(...)` and NEVER posts any "Syncing" or persistent status notification.
 * - Runs only when network is connected and battery is not low.
 * - Refreshes the user's `chats_index`, profile (including Chess/Ludo stats), warms peer avatars
 *   into Coil's disk cache, and flushes any pending `✓✓` delivery receipts so cold starts always
 *   render fresh data instantaneously with zero visible syncing pills.
 */
class MorganBackgroundSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val appCtx = applicationContext
        return try {
            FirebaseProvider.ensureInitialized(appCtx)
            val uid = FirebaseProvider.getAuth(appCtx).getOrNull()?.currentUser?.uid
                ?: PushDiagnosticsStore.resolveCurrentUid(appCtx)
                ?: return Result.success()

            val lastRunPrefs = appCtx.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
            val nowMs = System.currentTimeMillis()
            val lastRunMs = lastRunPrefs.getLong(KEY_LAST_RUN_MS_PREFIX + uid, 0L)
            if ((nowMs - lastRunMs) < MIN_SYNC_INTERVAL_MS) {
                return Result.success()
            }

            val firestore = FirebaseProvider.getFirestore(appCtx).getOrNull() ?: return Result.retry()
            val auth = FirebaseProvider.getAuth(appCtx).getOrNull() ?: return Result.retry()
            val parserRepo = ChatRepository(firestore, auth)

            // 1. Refresh current user's profile (including latest Ludo & Chess stats)
            runCatching {
                val profSnap = withTimeout(OP_TIMEOUT_MS) {
                    firestore.collection("users").document(uid).get(Source.DEFAULT).await()
                }
                if (profSnap.exists()) {
                    val profile = parserRepo.parseUserProfileSnapshot(profSnap)
                    OfflineSnapshotStore.saveProfile(appCtx, uid, profile)
                    AppPreloader.updateCachedProfile(profile)
                }
            }

            // 2. Refresh recent chats_index + unread counts silently (single query reused for delivery sweep)
            val rawChatDocs = runCatching {
                withTimeout(OP_TIMEOUT_MS) {
                    firestore.collection("chats")
                        .whereArrayContains("participantIds", uid)
                        .limit(80L)
                        .get(Source.DEFAULT)
                        .await()
                        .documents
                }
            }.getOrDefault(emptyList())

            val freshChats = rawChatDocs
                .mapNotNull { doc -> runCatching { parserRepo.parseChatRoomSnapshot(doc) }.getOrNull() }
                .filterNot { it.deletedForEveryone }
                .sortedByDescending { it.lastMessageTimestampMs }

            if (freshChats.isNotEmpty()) {
                OfflineSnapshotStore.saveChats(appCtx, uid, freshChats)
                AppPreloader.updateCachedChats(freshChats)

                // Warm top peer & group avatars into Coil's disk cache silently
                val imageLoader = MorganGifImageLoader.get(appCtx)
                val avatarUrls = LinkedHashSet<String>()
                freshChats.take(15).forEach { room ->
                    if (room.groupIconUrl.startsWith("http")) avatarUrls.add(room.groupIconUrl)
                    room.participantInfo.values.forEach { info ->
                        if (info.photoURL.startsWith("http")) avatarUrls.add(info.photoURL)
                    }
                }
                avatarUrls.take(24).forEach { url ->
                    runCatching {
                        imageLoader.enqueue(
                            MorganImageRequests.buildAvatarRequest(
                                context = appCtx,
                                url = url,
                                bucketPx = MorganImageRequests.AVATAR_MEDIUM_PX
                            )
                        )
                    }
                }
            }

            // 3. Flush any pending ✓✓ delivery acknowledgments silently reusing rawChatDocs (zero extra chats read)
            if (rawChatDocs.isNotEmpty()) {
                runCatching {
                    NotificationWatcher.sweepChatDocuments(appCtx, firestore, uid, rawChatDocs)
                }
            }
            lastRunPrefs.edit().putLong(KEY_LAST_RUN_MS_PREFIX + uid, nowMs).apply()

            Result.success()
        } catch (t: Throwable) {
            Log.w(TAG, "Silent background sync skipped: ${t.message}")
            if (runAttemptCount < 2) Result.retry() else Result.success()
        }
    }

    companion object {
        private const val TAG = "MorganBgSyncWorker"
        private const val UNIQUE_WORK_NAME = "morgan_silent_background_sync"
        private const val PREFS_NAME = "morgan_bg_sync_throttle"
        private const val KEY_LAST_RUN_MS_PREFIX = "last_run_ms_"
        private const val MIN_SYNC_INTERVAL_MS = 60L * 60L * 1_000L
        private const val OP_TIMEOUT_MS = 10_000L

        fun schedulePeriodicSync(context: Context) {
            runCatching {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .setRequiresBatteryNotLow(true)
                    .build()

                val request = PeriodicWorkRequestBuilder<MorganBackgroundSyncWorker>(
                    60L,
                    TimeUnit.MINUTES
                )
                    .setConstraints(constraints)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
                    .build()

                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniquePeriodicWork(
                        UNIQUE_WORK_NAME,
                        ExistingPeriodicWorkPolicy.KEEP,
                        request
                    )
            }.onFailure { err ->
                Log.w(TAG, "schedulePeriodicSync failed: ${err.message}")
            }
        }

        fun cancelPeriodicSync(context: Context) {
            runCatching {
                WorkManager.getInstance(context.applicationContext)
                    .cancelUniqueWork(UNIQUE_WORK_NAME)
            }
        }
    }
}
