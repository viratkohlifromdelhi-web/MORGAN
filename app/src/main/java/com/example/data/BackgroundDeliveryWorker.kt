package com.example.data

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.firestore.FirebaseFirestore
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.tasks.await

/**
 * WorkManager resilience worker supporting:
 * 1. Expedited targeted double-tick delivery acknowledgement when an FCM push arrives on a
 *    flaky connection and the immediate 5s Firestore write times out.
 * 2. Periodic 15-minute background sweep that checks for any undelivered incoming messages
 *    missing `deliveredTo.{uid}`, marks them delivered (`✓✓`), and surfaces missed alerts.
 */
class BackgroundDeliveryWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val appCtx = applicationContext
        FirebaseProvider.ensureInitialized(appCtx)
        AppNotificationManager.init(appCtx)

        val myUid = FirebaseProvider.getAuth(appCtx).getOrNull()?.currentUser?.uid?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: MorganLiveSyncService.getSavedUid(appCtx)
            ?: return Result.success()

        val targetChatId = inputData.getString(KEY_CHAT_ID)?.trim().orEmpty()
        val targetMessageId = inputData.getString(KEY_MESSAGE_ID)?.trim().orEmpty()

        return try {
            if (targetChatId.isNotBlank() && targetMessageId.isNotBlank()) {
                val db = FirebaseProvider.getFirestore(appCtx).getOrNull() ?: return Result.retry()
                markSingleMessageDelivered(db, targetChatId, targetMessageId, myUid)
            } else {
                NotificationWatcher.runOneShotBackgroundSweep(appCtx, myUid)
            }
            Result.success()
        } catch (t: Throwable) {
            Log.w(TAG, "BackgroundDeliveryWorker attempt $runAttemptCount failed: ${t.message}")
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val TAG = "BackgroundDeliveryWorker"
        private const val KEY_CHAT_ID = "chat_id"
        private const val KEY_MESSAGE_ID = "message_id"
        private const val PERIODIC_WORK_NAME = "morgan_periodic_delivery_sync"

        /**
         * Safely writes `deliveredTo.{uid}`, `deliveredAt`, and conditionally `status = "delivered"`
         * (NEVER downgrading `"read"`) on `chats/{chatId}/messages/{messageId}`, plus updates the
         * parent chat's `deliveryCursors.{uid}` and `lastMessageStatus` when appropriate.
         */
        suspend fun markSingleMessageDelivered(
            db: FirebaseFirestore,
            chatId: String,
            messageId: String,
            myUid: String
        ) {
            val now = System.currentTimeMillis()
            val chatRef = db.collection("chats").document(chatId)
            val msgRef = chatRef.collection("messages").document(messageId)

            db.runTransaction { tx ->
                val chatSnap = tx.get(chatRef)
                val msgSnap = tx.get(msgRef)
                if (!msgSnap.exists()) return@runTransaction null

                val senderId = msgSnap.getString("senderId").orEmpty()
                if (senderId.isBlank() || senderId == myUid || senderId == ChatSchemaConstants.SYSTEM_SENDER_ID) {
                    return@runTransaction null
                }

                @Suppress("UNCHECKED_CAST")
                val deliveredTo = msgSnap.get("deliveredTo") as? Map<String, Any?>
                @Suppress("UNCHECKED_CAST")
                val readBy = msgSnap.get("readBy") as? Map<String, Any?>
                val alreadyDelivered = ((deliveredTo?.get(myUid) as? Number)?.toLong() ?: 0L) > 0L
                val alreadyRead = ((readBy?.get(myUid) as? Number)?.toLong() ?: 0L) > 0L

                val isGroup = chatSnap.getBoolean("isGroup") == true
                val participantIds = (chatSnap.get("participantIds") as? List<*>)
                    ?.mapNotNull { it as? String }
                    ?.filter { it.isNotBlank() }
                    .orEmpty()

                if (!alreadyDelivered && !alreadyRead) {
                    val updates = mutableMapOf<String, Any>(
                        "deliveredTo.$myUid" to now
                    )
                    val existingDeliveredAt = (msgSnap.get("deliveredAt") as? Number)?.toLong() ?: 0L
                    if (existingDeliveredAt <= 0L) {
                        updates["deliveredAt"] = now
                    }
                    val currentStatus = msgSnap.getString("status").orEmpty()
                    val otherRecipients = participantIds.filter { it != senderId }
                    val allRecipientsDelivered = if (!isGroup) {
                        true
                    } else {
                        otherRecipients.isNotEmpty() && otherRecipients.all { uid ->
                            uid == myUid ||
                                ((deliveredTo?.get(uid) as? Number)?.toLong() ?: 0L) > 0L ||
                                ((readBy?.get(uid) as? Number)?.toLong() ?: 0L) > 0L
                        }
                    }
                    // Strictly preserve "read" — only advance blank/"sent" -> "delivered"
                    if (!currentStatus.equals("read", ignoreCase = true) &&
                        (currentStatus.isBlank() || currentStatus.equals("sent", ignoreCase = true)) &&
                        allRecipientsDelivered
                    ) {
                        updates["status"] = "delivered"
                    }
                    tx.update(msgRef, updates)
                }

                if (chatSnap.exists()) {
                    @Suppress("UNCHECKED_CAST")
                    val cursors = chatSnap.get("deliveryCursors") as? Map<String, Any?>
                    val existingCursor = (cursors?.get(myUid) as? Number)?.toLong() ?: 0L
                    val lastStatus = chatSnap.getString("lastMessageStatus").orEmpty()
                    val lastSender = chatSnap.getString("lastMessageSenderId").orEmpty()
                    val chatUpdates = mutableMapOf<String, Any>(
                        "deliveryCursors.$myUid" to maxOf(existingCursor, now)
                    )
                    if (!isGroup &&
                        lastSender.isNotBlank() &&
                        lastSender != myUid &&
                        !lastStatus.equals("read", ignoreCase = true) &&
                        (lastStatus.isBlank() || lastStatus.equals("sent", ignoreCase = true))
                    ) {
                        chatUpdates["lastMessageStatus"] = "delivered"
                    }
                    tx.update(chatRef, chatUpdates)
                }
                null
            }.await()
        }

        fun enqueueImmediateMessageDelivery(context: Context, chatId: String, messageId: String) {
            if (chatId.isBlank() || messageId.isBlank()) return
            runCatching {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val input = Data.Builder()
                    .putString(KEY_CHAT_ID, chatId)
                    .putString(KEY_MESSAGE_ID, messageId)
                    .build()
                val request = OneTimeWorkRequestBuilder<BackgroundDeliveryWorker>()
                    .setConstraints(constraints)
                    .setInputData(input)
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .build()
                WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                    "deliver_${chatId}_$messageId",
                    ExistingWorkPolicy.KEEP,
                    request
                )
            }.onFailure { err ->
                Log.w(TAG, "Failed to enqueue expedited delivery worker: ${err.message}")
            }
        }

        fun schedulePeriodicFallback(context: Context) {
            runCatching {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val request = PeriodicWorkRequestBuilder<BackgroundDeliveryWorker>(
                    15L,
                    TimeUnit.MINUTES
                )
                    .setConstraints(constraints)
                    .build()
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    PERIODIC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            }.onFailure { err ->
                Log.w(TAG, "Failed scheduling periodic WorkManager fallback: ${err.message}")
            }
        }

        fun cancelPeriodicFallback(context: Context) {
            runCatching {
                WorkManager.getInstance(context.applicationContext).cancelUniqueWork(PERIODIC_WORK_NAME)
            }
        }
    }
}
