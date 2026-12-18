package com.example.data

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.R
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestore
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

data class DeliveryAckResult(
    val success: Boolean,
    val summary: String
)

/**
 * Dual-path server-confirmed double-tick (`✓✓` Delivered) engine targeting the named Firestore DB
 * (`ai-studio-android-morgan-37aecb25-386b-481c-959f-ce91c61aed81`):
 *
 * - **Path A — Direct Low-Latency Firestore REST `PATCH` (~250ms):**
 *   Bypasses Firestore gRPC cold-boot lag on Android 10–12 devices so the server receives the
 *   delivery receipt immediately before Doze/OEM kills the process.
 * - **Path B — Firestore SDK Transaction + `waitForPendingWrites()`:**
 *   Runs a transactional update and explicitly blocks until local writes flush to Firestore servers.
 */
object FastDeliveryAckEngine {
    private const val TAG = "FastDeliveryAck"
    private const val FIREBASE_PROJECT_ID = "gen-lang-client-0754090753"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val restClient: OkHttpClient by lazy {
        MorganHttpClient.base.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .writeTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    private fun baseDocumentsUrl(): String =
        "https://firestore.googleapis.com/v1/projects/$FIREBASE_PROJECT_ID" +
            "/databases/${FirebaseProvider.FIRESTORE_DATABASE_ID}/documents"

    private fun enc(segment: String): String =
        URLEncoder.encode(segment, "UTF-8").replace("+", "%20")

    fun acknowledgeDeliveryBlocking(
        context: Context,
        chatId: String,
        messageId: String,
        myUid: String,
        isGroupHint: Boolean = false
    ): DeliveryAckResult {
        val now = System.currentTimeMillis()
        val restRes = tryDirectRestDeliveryAck(
            context = context,
            chatId = chatId,
            messageId = messageId,
            myUid = myUid,
            now = now,
            isGroupHint = isGroupHint
        )
        if (restRes.success) return restRes

        val sdkRes = tryFirestoreSdkDeliveryAck(
            context = context,
            chatId = chatId,
            messageId = messageId,
            myUid = myUid,
            now = now
        )
        if (sdkRes.success) return sdkRes

        return DeliveryAckResult(
            success = false,
            summary = "REST(${restRes.summary}) / SDK(${sdkRes.summary})"
        )
    }

    private fun tryDirectRestDeliveryAck(
        context: Context,
        chatId: String,
        messageId: String,
        myUid: String,
        now: Long,
        isGroupHint: Boolean
    ): DeliveryAckResult {
        return try {
            val user = FirebaseProvider.getAuth(context).getOrNull()?.currentUser
                ?: return DeliveryAckResult(false, "No auth session")
            val idToken = Tasks.await(user.getIdToken(false), 4L, TimeUnit.SECONDS)?.token?.trim().orEmpty()
            if (idToken.isBlank()) return DeliveryAckResult(false, "Blank ID token")

            val msgDocUrl = "${baseDocumentsUrl()}/chats/${enc(chatId)}/messages/${enc(messageId)}"
            val getReq = Request.Builder()
                .url(msgDocUrl)
                .get()
                .header("Authorization", "Bearer $idToken")
                .build()

            val msgFields = restClient.newCall(getReq).execute().use { res ->
                if (!res.isSuccessful) {
                    return DeliveryAckResult(false, "GET HTTP ${res.code}")
                }
                val body = res.body?.string().orEmpty()
                JSONObject(body).optJSONObject("fields") ?: JSONObject()
            }

            val senderId = msgFields.optJSONObject("senderId")?.optString("stringValue").orEmpty()
            if (senderId.isBlank() || senderId == myUid || senderId == ChatSchemaConstants.SYSTEM_SENDER_ID) {
                return DeliveryAckResult(true, "OK (REST self/system skip)")
            }

            val existingDeliveredMap = msgFields.optJSONObject("deliveredTo")
                ?.optJSONObject("mapValue")
                ?.optJSONObject("fields")
            val existingReadMap = msgFields.optJSONObject("readBy")
                ?.optJSONObject("mapValue")
                ?.optJSONObject("fields")
            val alreadyDelivered = (existingDeliveredMap?.optJSONObject(myUid)?.optString("integerValue")?.toLongOrNull() ?: 0L) > 0L
            val alreadyRead = (existingReadMap?.optJSONObject(myUid)?.optString("integerValue")?.toLongOrNull() ?: 0L) > 0L
            val currentStatus = msgFields.optJSONObject("status")?.optString("stringValue").orEmpty()
            val existingDeliveredAt = msgFields.optJSONObject("deliveredAt")?.optString("integerValue")?.toLongOrNull() ?: 0L

            if (!alreadyDelivered && !alreadyRead) {
                val maskParams = mutableListOf<String>()
                val patchFields = JSONObject()

                // Update ONLY deliveredTo.`$myUid` via field mask so other recipients aren't clobbered
                patchFields.put(
                    "deliveredTo",
                    JSONObject().put(
                        "mapValue",
                        JSONObject().put(
                            "fields",
                            JSONObject().put(myUid, JSONObject().put("integerValue", now.toString()))
                        )
                    )
                )
                maskParams.add("updateMask.fieldPaths=" + enc("deliveredTo.`$myUid`"))

                if (existingDeliveredAt <= 0L) {
                    patchFields.put("deliveredAt", JSONObject().put("integerValue", now.toString()))
                    maskParams.add("updateMask.fieldPaths=deliveredAt")
                }

                // Never downgrade "read"; for DMs advance blank/"sent"/"sending" -> "delivered" immediately
                if (!isGroupHint &&
                    !currentStatus.equals("read", ignoreCase = true) &&
                    (currentStatus.isBlank() ||
                        currentStatus.equals("sent", ignoreCase = true) ||
                        currentStatus.equals("sending", ignoreCase = true))
                ) {
                    patchFields.put("status", JSONObject().put("stringValue", "delivered"))
                    maskParams.add("updateMask.fieldPaths=status")
                }

                val patchUrl = "$msgDocUrl?${maskParams.joinToString("&")}"
                val patchBody = JSONObject().put("fields", patchFields).toString()
                val patchReq = Request.Builder()
                    .url(patchUrl)
                    .patch(patchBody.toRequestBody(JSON_MEDIA_TYPE))
                    .header("Authorization", "Bearer $idToken")
                    .header("Content-Type", "application/json")
                    .build()

                restClient.newCall(patchReq).execute().use { res ->
                    if (!res.isSuccessful) {
                        val err = res.body?.string()?.take(120).orEmpty()
                        return DeliveryAckResult(false, "PATCH HTTP ${res.code}: $err")
                    }
                }
            }

            // Also update parent chat deliveryCursors.`$myUid` & lastMessageStatus (for DMs when not already read)
            runCatching {
                val chatDocUrl = "${baseDocumentsUrl()}/chats/${enc(chatId)}"
                val chatGet = Request.Builder()
                    .url(chatDocUrl)
                    .get()
                    .header("Authorization", "Bearer $idToken")
                    .build()
                val chatFields = restClient.newCall(chatGet).execute().use { res ->
                    if (!res.isSuccessful) null else JSONObject(res.body?.string().orEmpty()).optJSONObject("fields")
                }
                if (chatFields != null) {
                    val isGroup = chatFields.optJSONObject("isGroup")?.optBoolean("booleanValue", isGroupHint) ?: isGroupHint
                    val lastSender = chatFields.optJSONObject("lastMessageSenderId")?.optString("stringValue").orEmpty()
                    val lastStatus = chatFields.optJSONObject("lastMessageStatus")?.optString("stringValue").orEmpty()

                    val chatMasks = mutableListOf("updateMask.fieldPaths=" + enc("deliveryCursors.`$myUid`"))
                    val chatPatchFields = JSONObject().put(
                        "deliveryCursors",
                        JSONObject().put(
                            "mapValue",
                            JSONObject().put(
                                "fields",
                                JSONObject().put(myUid, JSONObject().put("integerValue", now.toString()))
                            )
                        )
                    )
                    if (!isGroup &&
                        lastSender.isNotBlank() &&
                        lastSender != myUid &&
                        !lastStatus.equals("read", ignoreCase = true) &&
                        (lastStatus.isBlank() ||
                            lastStatus.equals("sent", ignoreCase = true) ||
                            lastStatus.equals("sending", ignoreCase = true))
                    ) {
                        chatPatchFields.put("lastMessageStatus", JSONObject().put("stringValue", "delivered"))
                        chatMasks.add("updateMask.fieldPaths=lastMessageStatus")
                    }

                    val chatPatchReq = Request.Builder()
                        .url("$chatDocUrl?${chatMasks.joinToString("&")}")
                        .patch(JSONObject().put("fields", chatPatchFields).toString().toRequestBody(JSON_MEDIA_TYPE))
                        .header("Authorization", "Bearer $idToken")
                        .header("Content-Type", "application/json")
                        .build()
                    restClient.newCall(chatPatchReq).execute().close()
                }
            }

            DeliveryAckResult(true, "OK (REST)")
        } catch (t: Throwable) {
            Log.w(TAG, "Direct REST delivery ack failed for $chatId/$messageId: ${t.message}")
            DeliveryAckResult(false, t.message ?: t.javaClass.simpleName)
        }
    }

    private fun tryFirestoreSdkDeliveryAck(
        context: Context,
        chatId: String,
        messageId: String,
        myUid: String,
        now: Long
    ): DeliveryAckResult {
        return try {
            val db = FirebaseProvider.getFirestore(context).getOrNull()
                ?: return DeliveryAckResult(false, "Firestore null")
            val chatRef = db.collection("chats").document(chatId)
            val msgRef = chatRef.collection("messages").document(messageId)

            val task = db.runTransaction { tx ->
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
                    val updates = mutableMapOf<String, Any>("deliveredTo.$myUid" to now)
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
                    if (!currentStatus.equals("read", ignoreCase = true) &&
                        (currentStatus.isBlank() ||
                            currentStatus.equals("sent", ignoreCase = true) ||
                            currentStatus.equals("sending", ignoreCase = true)) &&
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
                        (lastStatus.isBlank() ||
                            lastStatus.equals("sent", ignoreCase = true) ||
                            lastStatus.equals("sending", ignoreCase = true))
                    ) {
                        chatUpdates["lastMessageStatus"] = "delivered"
                    }
                    tx.update(chatRef, chatUpdates)
                }
                null
            }

            Tasks.await(task, 8L, TimeUnit.SECONDS)
            // Ensure local offline-cache write actually flushes to Firestore servers before returning!
            runCatching {
                Tasks.await(db.waitForPendingWrites(), 6L, TimeUnit.SECONDS)
            }
            DeliveryAckResult(true, "OK (SDK)")
        } catch (t: Throwable) {
            Log.w(TAG, "SDK delivery ack failed for $chatId/$messageId: ${t.message}")
            DeliveryAckResult(false, t.message ?: t.javaClass.simpleName)
        }
    }
}

/**
 * Android 10–15 safe WorkManager resilience worker:
 * - On Android 12+ (API 31+): uses `setExpedited(RUN_AS_NON_EXPEDITED_WORK_REQUEST)`.
 * - On Android 10 & 11 (API 29–30): skips `setExpedited()` (which requires a foreground service
 *   notification on API <= 30 and previously crashed silently) AND safely implements `getForegroundInfo()`.
 * - Runs the same Dual-Path REST + Firestore `waitForPendingWrites()` ACK engine.
 */
class BackgroundDeliveryWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val ctx = applicationContext
        AppNotificationManager.init(ctx)
        val notification = NotificationCompat.Builder(ctx, AppNotificationManager.CHANNEL_CHAT_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_morgan)
            .setContentTitle("Morgan")
            .setContentText("Syncing message delivery…")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .build()
        return ForegroundInfo(FOREGROUND_FALLBACK_ID, notification)
    }

    override suspend fun doWork(): Result {
        val appCtx = applicationContext
        FirebaseProvider.ensureInitialized(appCtx)
        AppNotificationManager.init(appCtx)

        val myUid = inputData.getString(KEY_MY_UID)?.trim()?.takeIf { it.isNotBlank() }
            ?: PushDiagnosticsStore.resolveCurrentUid(appCtx)
            ?: return Result.success()

        val targetChatId = inputData.getString(KEY_CHAT_ID)?.trim().orEmpty()
        val targetMessageId = inputData.getString(KEY_MESSAGE_ID)?.trim().orEmpty()
        val isGroup = inputData.getBoolean(KEY_IS_GROUP, false)

        return try {
            if (targetChatId.isNotBlank() && targetMessageId.isNotBlank()) {
                val ack = FastDeliveryAckEngine.acknowledgeDeliveryBlocking(
                    context = appCtx,
                    chatId = targetChatId,
                    messageId = targetMessageId,
                    myUid = myUid,
                    isGroupHint = isGroup
                )
                PushDiagnosticsStore.recordDoubleTickResult(appCtx, "Worker: ${ack.summary}")
                if (!ack.success) {
                    return if (runAttemptCount < 4) Result.retry() else Result.failure()
                }
            } else {
                NotificationWatcher.runOneShotBackgroundSweep(appCtx, myUid)
            }
            Result.success()
        } catch (t: Throwable) {
            Log.w(TAG, "BackgroundDeliveryWorker attempt $runAttemptCount failed: ${t.message}")
            if (runAttemptCount < 4) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val TAG = "BackgroundDeliveryWorker"
        private const val KEY_CHAT_ID = "chat_id"
        private const val KEY_MESSAGE_ID = "message_id"
        private const val KEY_MY_UID = "my_uid"
        private const val KEY_IS_GROUP = "is_group"
        private const val PERIODIC_WORK_NAME = "morgan_periodic_delivery_sync"
        private const val FOREGROUND_FALLBACK_ID = 9_112

        fun enqueueImmediateMessageDelivery(
            context: Context,
            chatId: String,
            messageId: String,
            myUid: String = "",
            isGroup: Boolean = false
        ) {
            if (chatId.isBlank() || messageId.isBlank()) return
            runCatching {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val input = Data.Builder()
                    .putString(KEY_CHAT_ID, chatId)
                    .putString(KEY_MESSAGE_ID, messageId)
                    .putString(KEY_MY_UID, myUid)
                    .putBoolean(KEY_IS_GROUP, isGroup)
                    .build()
                val builder = OneTimeWorkRequestBuilder<BackgroundDeliveryWorker>()
                    .setConstraints(constraints)
                    .setInputData(input)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10L, TimeUnit.SECONDS)

                // CRITICAL ANDROID 10 & 11 FIX: setExpedited() on API <= 30 invokes getForegroundInfo()
                // and can fail silently or flash a sticky notification; only request expedited on API 31+.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    builder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                }

                WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                    "deliver_${chatId}_$messageId",
                    ExistingWorkPolicy.KEEP,
                    builder.build()
                )
            }.onFailure { err ->
                Log.w(TAG, "Failed to enqueue delivery worker: ${err.message}")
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
