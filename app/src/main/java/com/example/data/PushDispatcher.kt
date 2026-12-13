package com.example.data

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class PushDispatchResult(
    val isSuccess: Boolean,
    val httpCode: Int,
    val responseBody: String,
    val recipientCount: Int,
    val error: String = ""
)

/**
 * Application-scoped push notification dispatcher & FCM device token manager.
 *
 * - Syncs each user's FCM token to the named Firestore DB
 *   (`ai-studio-android-morgan-37aecb25-386b-481c-959f-ce91c61aed81`) under `users/{uid}`
 *   with BOTH `fcmToken`, `fcmTokens = arrayUnion(token)`, and `fcmUpdatedAt = System.currentTimeMillis()`.
 * - Dispatches high-priority **data-only** FCM notifications via Supabase Edge Function
 *   `https://tjzgdzsasqrqukgmacho.supabase.co/functions/v1/send-push` with proper Supabase
 *   `apikey` + `Authorization: Bearer <supabase_key>` + required `x-firebase-token` headers,
 *   exponential backoff retries (`1s`, `3s`), strictly String-only `data` map values, and full
 *   live diagnostics persisted to [PushDiagnosticsStore].
 * - NEVER skips dispatching based on RTDB online presence (RTDB presence can remain stale for
 *   15–60s after closing an app); the receiving device decides whether to suppress the banner.
 */
object PushDispatcher {
    private const val TAG = "PushDispatcher"
    private const val LEGACY_PREFS_NAME = "morgan_fcm_prefs"
    private const val KEY_LAST_TOKEN = "last_fcm_token"
    private const val DEFAULT_DISPATCH_URL =
        "https://tjzgdzsasqrqukgmacho.supabase.co/functions/v1/send-push"
    private const val PLACEHOLDER_SUPABASE_KEY = "YOUR_SUPABASE_PUBLISHABLE_KEY"
    private const val DEFAULT_SUPABASE_PUBLISHABLE_KEY =
        "sb_publishable_GiLSel7MhyJbEk4JqFGGnQ_hWskzdod"

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .connectionPool(ConnectionPool(5, 5, TimeUnit.MINUTES))
            .retryOnConnectionFailure(true)
            .build()
    }

    // Fast in-memory recipient token cache to avoid sequential Firestore reads on every message send
    private val cachedRecipientTokens = ConcurrentHashMap<String, List<String>>()

    @Volatile
    private var appContextRef: Context? = null

    @Volatile
    private var cachedLocalToken: String? = null

    fun bindContext(context: Context) {
        appContextRef = context.applicationContext
    }

    private fun resolveDispatchUrl(): String {
        val configured = runCatching { BuildConfig.PUSH_DISPATCH_URL }.getOrNull()?.trim().orEmpty()
        return if (configured.startsWith("http://") || configured.startsWith("https://")) {
            configured
        } else {
            DEFAULT_DISPATCH_URL
        }
    }

    private fun resolveSupabaseKey(): String {
        val fromConfig = runCatching { BuildConfig.SUPABASE_PUBLISHABLE_KEY }.getOrNull()?.trim().orEmpty()
        return if (fromConfig.isBlank() || fromConfig == PLACEHOLDER_SUPABASE_KEY) {
            DEFAULT_SUPABASE_PUBLISHABLE_KEY
        } else {
            fromConfig
        }
    }

    fun syncFcmToken(context: Context, uid: String, displayName: String = "") {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return
        val appCtx = context.applicationContext
        appContextRef = appCtx
        PushDiagnosticsStore.saveCurrentUser(appCtx, cleanUid, displayName)

        scope.launch {
            refreshFcmTokenNow(appCtx, cleanUid)
        }
    }

    private fun checkGooglePlayServicesStatus(context: Context): String = runCatching {
        when (val code = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)) {
            ConnectionResult.SUCCESS -> "SUCCESS"
            ConnectionResult.SERVICE_MISSING -> "SERVICE_MISSING"
            ConnectionResult.SERVICE_UPDATING -> "SERVICE_UPDATING"
            ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED -> "UPDATE_REQUIRED"
            ConnectionResult.SERVICE_DISABLED -> "SERVICE_DISABLED"
            ConnectionResult.SERVICE_INVALID -> "SERVICE_INVALID"
            else -> "CODE_$code"
        }
    }.getOrElse { err ->
        "CHECK_ERR(${err.javaClass.simpleName})"
    }

    private fun formatExceptionChain(err: Throwable): String {
        val primary = if (err is ExecutionException && err.cause != null) err.cause!! else err
        val primaryPart = "${primary.javaClass.simpleName}: ${primary.message.orEmpty().ifBlank { "no message" }}"
        val nested = primary.cause
        return if (nested != null && nested !== primary) {
            "$primaryPart | cause=${nested.javaClass.simpleName}: ${nested.message.orEmpty().ifBlank { "no message" }}"
        } else {
            primaryPart
        }
    }

    private fun resolveExistingLocalToken(appCtx: Context): String {
        cachedLocalToken?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        PushDiagnosticsStore.getSavedToken(appCtx)?.trim()?.takeIf { it.isNotBlank() }?.let {
            cachedLocalToken = it
            return it
        }
        return runCatching {
            appCtx.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LAST_TOKEN, null)
                ?.trim()
        }.getOrNull()?.takeIf { it.isNotBlank() }?.also {
            cachedLocalToken = it
        }.orEmpty()
    }

    suspend fun refreshFcmTokenNow(context: Context, uid: String): Result<String> =
        withContext(Dispatchers.IO) {
            val cleanUid = uid.trim()
            if (cleanUid.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Missing UID"))
            }
            val appCtx = context.applicationContext
            appContextRef = appCtx

            val initState = FirebaseProvider.ensureInitialized(appCtx)
            val configSummary = FirebaseProvider.diagnosticFcmConfigSummary(appCtx)
            val gmsStatus = checkGooglePlayServicesStatus(appCtx)

            if (initState is FirebaseStartupState.Unavailable) {
                val diag = "Firebase init unavailable: ${initState.reason} | gms=$gmsStatus | $configSummary"
                Log.w(TAG, diag)
                PushDiagnosticsStore.recordTokenSync(appCtx, resolveExistingLocalToken(appCtx), diag)
                return@withContext Result.failure(IllegalStateException(diag))
            }

            // Ensure FCM auto-init is enabled (never call deleteToken() before fetching token)
            runCatching { FirebaseMessaging.getInstance().isAutoInitEnabled = true }

            val retryDelaysMs = longArrayOf(0L, 1_500L, 3_500L)
            var lastThrowable: Throwable? = null

            for (attempt in retryDelaysMs.indices) {
                if (retryDelaysMs[attempt] > 0L) {
                    delay(retryDelaysMs[attempt])
                }
                try {
                    val token = Tasks.await(
                        FirebaseMessaging.getInstance().token,
                        12L,
                        TimeUnit.SECONDS
                    )?.trim().orEmpty()

                    if (token.isNotBlank()) {
                        saveFcmTokenInternal(appCtx, cleanUid, token)
                        return@withContext Result.success(token)
                    }
                    lastThrowable = IllegalStateException("FCM returned an empty token (attempt ${attempt + 1}/3)")
                } catch (err: Throwable) {
                    lastThrowable = err
                    Log.w(
                        TAG,
                        "FCM token attempt ${attempt + 1}/3 failed for $cleanUid: ${formatExceptionChain(err)} | gms=$gmsStatus | $configSummary"
                    )
                }
            }

            val rootErr = lastThrowable ?: IllegalStateException("FCM token registration failed")
            val detailedDiag = "${formatExceptionChain(rootErr)} | gms=$gmsStatus | $configSummary"
            val preservedToken = resolveExistingLocalToken(appCtx)
            PushDiagnosticsStore.recordTokenSync(
                appCtx,
                preservedToken,
                "Token fetch error: $detailedDiag"
            )
            Result.failure(IllegalStateException(detailedDiag, rootErr))
        }

    fun saveFcmToken(context: Context, uid: String, token: String) {
        val cleanUid = uid.trim()
        val cleanToken = token.trim()
        if (cleanUid.isBlank() || cleanToken.isBlank()) return
        val appCtx = context.applicationContext
        appContextRef = appCtx

        scope.launch {
            saveFcmTokenInternal(appCtx, cleanUid, cleanToken)
        }
    }

    private suspend fun saveFcmTokenInternal(appCtx: Context, uid: String, token: String) {
        cachedLocalToken = token
        runCatching {
            appCtx.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_TOKEN, token)
                .apply()
        }
        PushDiagnosticsStore.recordTokenSync(appCtx, token, "Syncing to named DB…")

        val db = FirebaseProvider.getFirestore(appCtx).getOrNull()
        if (db == null) {
            PushDiagnosticsStore.recordTokenSync(appCtx, token, "Firestore unavailable")
            return
        }
        val now = System.currentTimeMillis()
        runCatching {
            db.collection("users")
                .document(uid)
                .set(
                    mapOf(
                        "fcmToken" to token,
                        "fcmTokens" to FieldValue.arrayUnion(token),
                        "fcmUpdatedAt" to now
                    ),
                    SetOptions.merge()
                )
                .await()
            PushDiagnosticsStore.recordTokenSync(appCtx, token, "Synced to named DB")
        }.onFailure { err ->
            Log.w(TAG, "Failed saving FCM token to users/$uid: ${err.message}")
            PushDiagnosticsStore.recordTokenSync(appCtx, token, "DB save failed: ${err.message}")
        }
    }

    /**
     * Removes ONLY this device's FCM token from `users/{uid}` BEFORE `firebaseAuth.signOut()`.
     * Bounded by a short timeout so logout is never stalled offline.
     */
    suspend fun removeFcmTokenOnSignOut(context: Context?, uid: String?) {
        val cleanUid = uid?.trim().orEmpty()
        val appCtx = context?.applicationContext ?: appContextRef
        if (appCtx != null) {
            PushDiagnosticsStore.clearCurrentUser(appCtx)
        }
        if (cleanUid.isBlank()) return

        val token = cachedLocalToken?.takeIf { it.isNotBlank() }
            ?: appCtx?.let { PushDiagnosticsStore.getSavedToken(it) }
            ?: appCtx?.let { ctx ->
                runCatching {
                    ctx.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
                        .getString(KEY_LAST_TOKEN, null)
                        ?.trim()
                }.getOrNull()?.takeIf { it.isNotBlank() }
            }
            ?: withTimeoutOrNull(1_500L) {
                runCatching { FirebaseMessaging.getInstance().token.await()?.trim() }.getOrNull()
            }.orEmpty()

        if (token.isBlank()) return

        val db = FirebaseProvider.getFirestore(appCtx).getOrNull() ?: return
        withTimeoutOrNull(2_500L) {
            runCatching {
                val userRef = db.collection("users").document(cleanUid)
                val snap = runCatching { userRef.get().await() }.getOrNull()
                val updates = mutableMapOf<String, Any>(
                    "fcmTokens" to FieldValue.arrayRemove(token)
                )
                if (snap?.getString("fcmToken")?.trim() == token) {
                    updates["fcmToken"] = ""
                }
                userRef.update(updates).await()
            }.onFailure { err ->
                Log.w(TAG, "Failed removing FCM token on sign-out for $cleanUid: ${err.message}")
            }
        }
    }

    fun notifyNewMessage(
        chatId: String,
        messageId: String,
        senderId: String,
        senderName: String,
        recipientUids: List<String>,
        preview: String,
        isGroup: Boolean = false,
        groupName: String = "",
        mediaType: String = "text"
    ) {
        val cleanRecipients = recipientUids
            .map { it.trim() }
            .filter { it.isNotBlank() && it != senderId && it != ChatSchemaConstants.DEMO_ARIA_UID }
            .distinct()
        if (cleanRecipients.isEmpty() || chatId.isBlank()) return

        scope.launch {
            runCatching {
                val tokens = collectRecipientTokens(
                    recipientUids = cleanRecipients,
                    excludeSelfToken = true,
                    senderId = senderId,
                    enforceBlockList = !isGroup
                )
                if (tokens.isEmpty()) {
                    PushDiagnosticsStore.recordOutgoingPush(
                        context = appContextRef,
                        httpCode = 0,
                        responseBody = "",
                        recipientCount = 0,
                        error = "No recipient FCM tokens found for ${cleanRecipients.joinToString(",")}"
                    )
                    return@launch
                }

                val senderPhoto = AppPreloader.usersById.value[senderId]?.photoURL.orEmpty()
                val safeSender = senderName.ifBlank { "Morgan Friend" }
                val safePreview = preview.take(240)
                val nowStr = System.currentTimeMillis().toString()
                val dataObj = JSONObject().apply {
                    put("type", "chat_message")
                    put("chatId", chatId)
                    put("messageId", messageId)
                    put("senderId", senderId)
                    put("senderName", safeSender)
                    put("senderPhotoUrl", senderPhoto)
                    put("preview", safePreview)
                    put("body", safePreview)
                    put("title", if (isGroup && groupName.isNotBlank()) "$safeSender · $groupName" else safeSender)
                    put("isGroup", isGroup.toString())
                    put("groupName", groupName)
                    put("mediaType", mediaType.ifBlank { "text" })
                    put("timestamp", nowStr)
                    put("sentAtMs", nowStr)
                    put("priority", "HIGH")
                    put("dataOnly", "true")
                }

                postPushPayloadWithRetry(
                    tokens = tokens,
                    recipientUids = cleanRecipients,
                    title = if (isGroup && groupName.isNotBlank()) "$safeSender · $groupName" else safeSender,
                    body = safePreview,
                    data = dataObj
                )
            }.onFailure { err ->
                Log.w(TAG, "notifyNewMessage dispatch error: ${err.message}")
                PushDiagnosticsStore.recordOutgoingPush(
                    context = appContextRef,
                    httpCode = 0,
                    responseBody = "",
                    recipientCount = cleanRecipients.size,
                    error = err.message ?: "Dispatch exception"
                )
            }
        }
    }

    fun sendChatPush(
        chatId: String,
        messageId: String,
        senderId: String,
        senderName: String,
        recipientUids: List<String>,
        body: String,
        isGroup: Boolean = false,
        groupName: String = "",
        mediaType: String = "text"
    ) {
        notifyNewMessage(
            chatId = chatId,
            messageId = messageId,
            senderId = senderId,
            senderName = senderName,
            recipientUids = recipientUids,
            preview = body,
            isGroup = isGroup,
            groupName = groupName,
            mediaType = mediaType
        )
    }

    fun notifyGameInvite(
        gameType: String,
        roomCode: String,
        senderId: String,
        senderName: String,
        recipientUids: List<String>,
        preview: String
    ) {
        val cleanRecipients = recipientUids
            .map { it.trim() }
            .filter { it.isNotBlank() && it != senderId && it != ChatSchemaConstants.DEMO_ARIA_UID }
            .distinct()
        val cleanCode = roomCode.trim().uppercase()
        if (cleanRecipients.isEmpty() || cleanCode.isBlank()) return

        scope.launch {
            runCatching {
                val tokens = collectRecipientTokens(
                    recipientUids = cleanRecipients,
                    excludeSelfToken = true,
                    senderId = senderId,
                    enforceBlockList = true
                )
                if (tokens.isEmpty()) return@launch

                val safeSender = senderName.ifBlank { "Friend" }
                val safePreview = preview.take(240)
                val nowStr = System.currentTimeMillis().toString()
                val dataObj = JSONObject().apply {
                    put("type", "game_invite")
                    put("gameType", gameType.trim().lowercase().ifBlank { "ludo" })
                    put("roomCode", cleanCode)
                    put("senderId", senderId)
                    put("senderName", safeSender)
                    put("preview", safePreview)
                    put("timestamp", nowStr)
                    put("sentAtMs", nowStr)
                    put("priority", "HIGH")
                    put("dataOnly", "true")
                }

                postPushPayloadWithRetry(
                    tokens = tokens,
                    recipientUids = cleanRecipients,
                    title = "$safeSender invited you to play",
                    body = safePreview,
                    data = dataObj
                )
            }.onFailure { err ->
                Log.w(TAG, "notifyGameInvite dispatch error: ${err.message}")
            }
        }
    }

    fun notifyChatRequest(
        senderId: String,
        senderName: String,
        recipientUid: String
    ) {
        val cleanRecipient = recipientUid.trim()
        if (cleanRecipient.isBlank() || cleanRecipient == senderId || cleanRecipient == ChatSchemaConstants.DEMO_ARIA_UID) return
        val safeSender = senderName.trim().ifBlank { "Someone" }
        dispatchSocialPush(
            eventType = "chat_request",
            senderId = senderId,
            senderName = safeSender,
            recipientUid = cleanRecipient,
            title = "New Chat Request",
            body = "$safeSender sent you a chat request"
        )
    }

    fun notifyChatRequestAccepted(
        acceptorId: String,
        acceptorName: String,
        requesterUid: String
    ) {
        val cleanRecipient = requesterUid.trim()
        if (cleanRecipient.isBlank() || cleanRecipient == acceptorId || cleanRecipient == ChatSchemaConstants.DEMO_ARIA_UID) return
        val safeAcceptor = acceptorName.trim().ifBlank { "Someone" }
        dispatchSocialPush(
            eventType = "chat_request_accepted",
            senderId = acceptorId,
            senderName = safeAcceptor,
            recipientUid = cleanRecipient,
            title = "Request Accepted",
            body = "$safeAcceptor accepted your chat request"
        )
    }

    fun notifyNewFollower(
        followerId: String,
        followerHandleOrName: String,
        targetUid: String
    ) {
        val cleanRecipient = targetUid.trim()
        if (cleanRecipient.isBlank() || cleanRecipient == followerId || cleanRecipient == ChatSchemaConstants.DEMO_ARIA_UID) return
        val safeHandle = followerHandleOrName.trim().ifBlank { "Someone" }
        dispatchSocialPush(
            eventType = "new_follower",
            senderId = followerId,
            senderName = safeHandle,
            recipientUid = cleanRecipient,
            title = "New Follower",
            body = "$safeHandle started following you"
        )
    }

    private fun dispatchSocialPush(
        eventType: String,
        senderId: String,
        senderName: String,
        recipientUid: String,
        title: String,
        body: String
    ) {
        scope.launch {
            runCatching {
                val tokens = collectRecipientTokens(
                    recipientUids = listOf(recipientUid),
                    excludeSelfToken = true,
                    senderId = senderId,
                    enforceBlockList = true
                )
                if (tokens.isEmpty()) return@launch
                val senderPhoto = AppPreloader.usersById.value[senderId]?.photoURL.orEmpty()
                val nowStr = System.currentTimeMillis().toString()
                val dataObj = JSONObject().apply {
                    put("type", eventType)
                    put("senderId", senderId)
                    put("senderName", senderName)
                    put("senderPhotoUrl", senderPhoto)
                    put("title", title)
                    put("body", body)
                    put("preview", body)
                    put("timestamp", nowStr)
                    put("sentAtMs", nowStr)
                    put("priority", "HIGH")
                    put("dataOnly", "true")
                }
                postPushPayloadWithRetry(
                    tokens = tokens,
                    recipientUids = listOf(recipientUid),
                    title = title,
                    body = body,
                    data = dataObj
                )
            }.onFailure { err ->
                Log.w(TAG, "dispatchSocialPush($eventType) error: ${err.message}")
            }
        }
    }

    /**
     * 1-tap live Push Diagnostics test: refreshes this device's FCM token, syncs it to the named
     * Firestore DB, and invokes `send-push` targeting ONLY this device so you can verify closed-app
     * delivery and exact HTTP response status/body in seconds.
     */
    suspend fun sendTestPushToSelf(
        context: Context,
        uid: String,
        displayName: String = "Morgan Push Test"
    ): PushDispatchResult = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) {
            return@withContext PushDispatchResult(
                isSuccess = false,
                httpCode = 0,
                responseBody = "",
                recipientCount = 0,
                error = "Not signed in"
            )
        }

        val tokenRes = refreshFcmTokenNow(appCtx, cleanUid)
        var token = tokenRes.getOrNull()?.trim().orEmpty()

        // If live FCM token fetch failed transiently, fall back to any valid cached local token
        // or the user's saved token in the named Firestore DB so Supabase send-push can still be tested.
        if (token.isBlank()) {
            token = resolveExistingLocalToken(appCtx)
        }
        if (token.isBlank()) {
            val db = FirebaseProvider.getFirestore(appCtx).getOrNull()
            if (db != null) {
                val snap = runCatching {
                    withTimeoutOrNull(3_500L) {
                        db.collection("users").document(cleanUid).get().await()
                    }
                }.getOrNull()
                if (snap != null && snap.exists()) {
                    val direct = snap.getString("fcmToken")?.trim().orEmpty()
                    val fromList = (snap.get("fcmTokens") as? List<*>)
                        ?.mapNotNull { (it as? String)?.trim() }
                        ?.lastOrNull { it.isNotBlank() }
                        .orEmpty()
                    token = direct.ifBlank { fromList }
                    if (token.isNotBlank()) {
                        cachedLocalToken = token
                    }
                }
            }
        }

        if (token.isBlank()) {
            val err = tokenRes.exceptionOrNull()?.message
                ?: "Unable to fetch FCM token | gms=${checkGooglePlayServicesStatus(appCtx)} | ${FirebaseProvider.diagnosticFcmConfigSummary(appCtx)}"
            PushDiagnosticsStore.recordOutgoingPush(appCtx, 0, "", 0, err)
            return@withContext PushDispatchResult(
                isSuccess = false,
                httpCode = 0,
                responseBody = "",
                recipientCount = 0,
                error = err
            )
        }

        val now = System.currentTimeMillis()
        val dataObj = JSONObject().apply {
            put("type", "chat_message")
            put("isTest", "true")
            put("chatId", "push_self_test_$cleanUid")
            put("messageId", "test_$now")
            put("senderId", cleanUid)
            put("senderName", displayName.ifBlank { "Morgan Push Test" })
            put("senderPhotoUrl", "")
            put("preview", "Test push delivered cleanly! Your background notifications are active.")
            put("isGroup", "false")
            put("groupName", "")
            put("mediaType", "text")
            put("timestamp", now.toString())
            put("sentAtMs", now.toString())
            put("priority", "HIGH")
            put("dataOnly", "true")
        }

        postPushPayloadWithRetry(
            tokens = listOf(token),
            recipientUids = listOf(cleanUid),
            title = "Morgan Push Test",
            body = "Test push delivered cleanly!",
            data = dataObj
        )
    }

    /** Broadcasts an already approved release through the server-authorized send-push endpoint. */
    suspend fun broadcastUpdate(versionCode: Int): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(versionCode > 0) { "versionCode must be positive" }
            val appCtx = appContextRef ?: error("PushDispatcher is not initialized")
            val uid = FirebaseProvider.getAuth(appCtx).getOrNull()?.currentUser?.uid
                ?.trim()?.takeIf { it.isNotBlank() } ?: error("Sign in to broadcast an update")
            val idToken = withTimeoutOrNull(5_000L) {
                FirebaseProvider.getAuth(appCtx).getOrNull()?.currentUser?.getIdToken(false)?.await()?.token
            }?.trim().orEmpty().ifBlank { error("Unable to authenticate update broadcast") }
            val data = JSONObject().apply {
                put("type", "app_update")
                put("senderId", uid)
                put("versionCode", versionCode.toString())
                put("sentAtMs", System.currentTimeMillis().toString())
            }
            val payload = JSONObject().apply {
                put("action", "broadcast_approved_update")
                put("databaseId", FirebaseProvider.FIRESTORE_DATABASE_ID)
                put("priority", "HIGH")
                put("ttl", "60s")
                put("android", JSONObject().put("priority", "HIGH").put("ttl", "60s"))
                put("dataOnly", true)
                put("title", "Morgan update available")
                put("body", "A new approved version of Morgan is ready.")
                put("data", data)
            }.toString()
            val request = Request.Builder()
                .url(resolveDispatchUrl())
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .header("Content-Type", "application/json")
                .header("apikey", resolveSupabaseKey())
                .header("Authorization", "Bearer ${resolveSupabaseKey()}")
                .header("x-firebase-token", idToken)
                .build()
            httpClient.newCall(request).execute().use { response ->
                val responseText = response.body?.string().orEmpty()
                PushDiagnosticsStore.recordOutgoingPush(appCtx, response.code, responseText, 0,
                    if (response.isSuccessful) "" else "HTTP ${response.code}: ${responseText.take(240)}")
                check(response.isSuccessful) { "Update broadcast failed (HTTP ${response.code}): ${responseText.take(240)}" }
            }
        }
    }

    private suspend fun collectRecipientTokens(
        recipientUids: List<String>,
        excludeSelfToken: Boolean,
        senderId: String = "",
        enforceBlockList: Boolean = false
    ): List<String> {
        val tokens = LinkedHashSet<String>()
        val db = FirebaseProvider.getFirestore(appContextRef).getOrNull()
        val preloaded = AppPreloader.usersById.value
        val senderBlockedUids: Set<String> = if (enforceBlockList && senderId.isNotBlank()) {
            val cachedSender = AppPreloader.cachedCurrentUserProfile.value
            if (cachedSender != null && (cachedSender.uid == senderId || cachedSender.id == senderId)) {
                cachedSender.blockedUids.toSet()
            } else {
                emptySet()
            }
        } else {
            emptySet()
        }

        for (uid in recipientUids.take(32)) {
            if (enforceBlockList && uid in senderBlockedUids) {
                Log.d(TAG, "Skipping push to blocked user $uid")
                continue
            }

            // 1. Instant in-memory cache hit from AppPreloader.usersById (0ms, zero Firestore round-trip)
            val cachedProfile = preloaded[uid]
            if (cachedProfile != null) {
                if (enforceBlockList && senderId.isNotBlank() && senderId in cachedProfile.blockedUids) {
                    Log.d(TAG, "Skipping push: cached recipient $uid blocked sender $senderId")
                    continue
                }
                val fromProfile = LinkedHashSet<String>()
                cachedProfile.fcmToken.trim().takeIf { it.isNotBlank() }?.let { fromProfile.add(it) }
                cachedProfile.fcmTokens.map { it.trim() }.filter { it.isNotBlank() }.forEach { fromProfile.add(it) }
                if (fromProfile.isNotEmpty()) {
                    val tokenList = fromProfile.toList()
                    cachedRecipientTokens[uid] = tokenList
                    tokens.addAll(tokenList)
                    continue
                }
            }

            // 2. Warm local token cache hit from previous sends
            val warmCached = cachedRecipientTokens[uid]
            if (!warmCached.isNullOrEmpty()) {
                tokens.addAll(warmCached)
                continue
            }

            // 3. Cache miss ONLY: fall back to a bounded Firestore lookup and cache the result
            if (db != null) {
                val snap = runCatching {
                    withTimeoutOrNull(2_500L) {
                        db.collection("users").document(uid).get().await()
                    }
                }.getOrNull()
                if (snap != null && snap.exists()) {
                    if (enforceBlockList && senderId.isNotBlank()) {
                        val theirBlocked = (snap.get("blockedUids") as? List<*>)
                            ?.mapNotNull { it as? String }
                            .orEmpty()
                        if (senderId in theirBlocked) {
                            Log.d(TAG, "Skipping push: recipient $uid blocked sender $senderId")
                            continue
                        }
                    }
                    val fetched = LinkedHashSet<String>()
                    val single = snap.getString("fcmToken")?.trim().orEmpty()
                    if (single.isNotBlank()) fetched.add(single)
                    val arr = (snap.get("fcmTokens") as? List<*>)
                        ?.mapNotNull { (it as? String)?.trim() }
                        ?.filter { it.isNotBlank() }
                        .orEmpty()
                    fetched.addAll(arr)
                    if (fetched.isNotEmpty()) {
                        val tokenList = fetched.toList()
                        cachedRecipientTokens[uid] = tokenList
                        tokens.addAll(tokenList)
                    }
                }
            }
        }

        if (excludeSelfToken) {
            cachedLocalToken?.takeIf { it.isNotBlank() }?.let { local ->
                tokens.remove(local)
            }
        }
        return tokens.toList()
    }

    private suspend fun postPushPayloadWithRetry(
        tokens: List<String>,
        recipientUids: List<String>,
        title: String,
        body: String,
        data: JSONObject
    ): PushDispatchResult {
        val url = resolveDispatchUrl()
        if (url.isBlank() || tokens.isEmpty()) {
            return PushDispatchResult(false, 0, "", 0, "No dispatch URL or tokens")
        }

        val supabaseKey = resolveSupabaseKey()
        // Keep Firebase ID token fetch tightly bounded so it never stalls push delivery
        val firebaseIdToken = runCatching {
            withTimeoutOrNull(5_000L) {
                FirebaseProvider.getAuth(appContextRef).getOrNull()
                    ?.currentUser
                    ?.getIdToken(false)
                    ?.await()
                    ?.token
            }
        }.getOrNull()?.trim().orEmpty()

        if (firebaseIdToken.isBlank()) return PushDispatchResult(false, 401, "", 0, "Sign in to send notifications")

        // Ensure every single value in `data` is strictly a String (FCM HTTP v1 rejects non-strings with 400)
        val cleanStringData = JSONObject()
        val keys = data.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = data.opt(k)
            cleanStringData.put(k, if (v == null || v === JSONObject.NULL) "" else v.toString())
        }
        if (cleanStringData.optString("sentAtMs").isBlank()) {
            cleanStringData.put("sentAtMs", System.currentTimeMillis().toString())
        }

        val androidConfig = JSONObject().apply {
            put("priority", "HIGH")
            put("ttl", "60s")
        }

        val bodyJson = JSONObject().apply {
            put("tokens", JSONArray(tokens))
            put("recipientUids", JSONArray(recipientUids))
            put("databaseId", FirebaseProvider.FIRESTORE_DATABASE_ID)
            put("priority", "HIGH")
            put("ttl", "60s")
            put("android", androidConfig)
            put("dataOnly", true)
            put("title", title)
            put("body", body)
            put("data", cleanStringData)
        }.toString()

        val backoffDelaysMs = longArrayOf(0L, 1_000L, 3_000L)
        var lastResult = PushDispatchResult(false, 0, "", tokens.size, "Not attempted")

        for (attempt in backoffDelaysMs.indices) {
            if (backoffDelaysMs[attempt] > 0L) {
                delay(backoffDelaysMs[attempt])
            }
            val reqBuilder = Request.Builder()
                .url(url)
                .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
                .header("Content-Type", "application/json")
                .header("apikey", supabaseKey)
                .header("Authorization", "Bearer $supabaseKey")
            if (firebaseIdToken.isNotBlank()) {
                reqBuilder.header("x-firebase-token", firebaseIdToken)
            }

            try {
                httpClient.newCall(reqBuilder.build()).execute().use { res ->
                    val respText = runCatching { res.body?.string().orEmpty() }.getOrDefault("")
                    val ok = res.isSuccessful
                    lastResult = PushDispatchResult(
                        isSuccess = ok,
                        httpCode = res.code,
                        responseBody = respText.take(360),
                        recipientCount = tokens.size,
                        error = if (ok) "" else "HTTP ${res.code}: ${respText.take(320).ifBlank { res.message }}"
                    )
                    PushDiagnosticsStore.recordOutgoingPush(
                        context = appContextRef,
                        httpCode = res.code,
                        responseBody = respText,
                        recipientCount = tokens.size,
                        error = lastResult.error
                    )
                    if (ok) {
                        return lastResult
                    }
                    Log.w(TAG, "Push dispatch attempt ${attempt + 1} non-2xx: HTTP ${res.code} | ${respText.take(320)}")
                    // Don't retry client 4xx errors (except 408 / 429)
                    if (res.code in 400..499 && res.code != 408 && res.code != 429) {
                        return lastResult
                    }
                }
            } catch (e: IOException) {
                val msg = e.message ?: "Network error"
                Log.w(TAG, "Push dispatch attempt ${attempt + 1} IO failure: $msg")
                lastResult = PushDispatchResult(
                    isSuccess = false,
                    httpCode = 0,
                    responseBody = "",
                    recipientCount = tokens.size,
                    error = msg
                )
                PushDiagnosticsStore.recordOutgoingPush(
                    context = appContextRef,
                    httpCode = 0,
                    responseBody = "",
                    recipientCount = tokens.size,
                    error = msg
                )
            }
        }
        return lastResult
    }
}
