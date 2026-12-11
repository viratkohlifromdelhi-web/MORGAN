package com.example.data

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject

/**
 * Fire-and-forget push notification dispatcher & FCM device token manager.
 *
 * - Syncs each user's FCM token to Firestore `users/{uid}` (`fcmToken` + `fcmTokens` array)
 *   using exclusively `FirebaseProvider.getFirestore(...)`.
 * - Removes the device's FCM token cleanly on sign-out BEFORE `firebaseAuth.signOut()`.
 * - Dispatches high-priority data-only FCM notifications via Supabase Edge Function
 *   (`BuildConfig.PUSH_DISPATCH_URL`) using async OkHttp so the UI thread is never blocked.
 */
object PushDispatcher {
    private const val TAG = "PushDispatcher"
    private const val PREFS_NAME = "morgan_fcm_prefs"
    private const val KEY_LAST_TOKEN = "last_fcm_token"
    private const val DEFAULT_DISPATCH_URL =
        "https://tjzgdzsasqrqukgmacho.supabase.co/functions/v1/send-push"

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    private var appContextRef: Context? = null

    @Volatile
    private var cachedLocalToken: String? = null

    private fun resolveDispatchUrl(): String {
        val configured = runCatching { BuildConfig.PUSH_DISPATCH_URL }.getOrNull()?.trim().orEmpty()
        return if (configured.startsWith("http://") || configured.startsWith("https://")) {
            configured
        } else {
            DEFAULT_DISPATCH_URL
        }
    }

    fun syncFcmToken(context: Context, uid: String) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return
        val appCtx = context.applicationContext
        appContextRef = appCtx

        scope.launch {
            runCatching {
                val token = FirebaseMessaging.getInstance().token.await()?.trim().orEmpty()
                if (token.isNotBlank()) {
                    saveFcmTokenInternal(appCtx, cleanUid, token)
                }
            }.onFailure { err ->
                Log.w(TAG, "FCM token fetch failed for $cleanUid: ${err.message}")
            }
        }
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
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_TOKEN, token)
                .apply()
        }
        val db = FirebaseProvider.getFirestore(appCtx).getOrNull() ?: return
        runCatching {
            db.collection("users")
                .document(uid)
                .set(
                    mapOf(
                        "fcmToken" to token,
                        "fcmTokens" to FieldValue.arrayUnion(token),
                        "fcmUpdatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
                .await()
        }.onFailure { err ->
            Log.w(TAG, "Failed saving FCM token to users/$uid: ${err.message}")
        }
    }

    /**
     * Removes this device's FCM token from `users/{uid}` BEFORE `firebaseAuth.signOut()`.
     * Bounded by a short timeout so logout is never stalled offline.
     */
    suspend fun removeFcmTokenOnSignOut(context: Context?, uid: String?) {
        val cleanUid = uid?.trim().orEmpty()
        if (cleanUid.isBlank()) return
        val appCtx = context?.applicationContext ?: appContextRef

        val token = cachedLocalToken?.takeIf { it.isNotBlank() }
            ?: appCtx?.let { ctx ->
                runCatching {
                    ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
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
                val tokens = collectRecipientTokens(cleanRecipients)
                if (tokens.isEmpty()) return@launch

                val senderPhoto = AppPreloader.usersById.value[senderId]?.photoURL.orEmpty()
                val dataObj = JSONObject().apply {
                    put("type", "chat_message")
                    put("chatId", chatId)
                    put("messageId", messageId)
                    put("senderId", senderId)
                    put("senderName", senderName.ifBlank { "Morgan Friend" })
                    put("senderPhotoUrl", senderPhoto)
                    put("preview", preview.take(240))
                    put("isGroup", isGroup.toString())
                    put("groupName", groupName)
                    put("mediaType", mediaType.ifBlank { "text" })
                }

                postPushPayload(
                    tokens = tokens,
                    recipientUids = cleanRecipients,
                    data = dataObj
                )
            }.onFailure { err ->
                Log.w(TAG, "notifyNewMessage dispatch error: ${err.message}")
            }
        }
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
                val tokens = collectRecipientTokens(cleanRecipients)
                if (tokens.isEmpty()) return@launch

                val dataObj = JSONObject().apply {
                    put("type", "game_invite")
                    put("gameType", gameType.trim().lowercase().ifBlank { "ludo" })
                    put("roomCode", cleanCode)
                    put("senderId", senderId)
                    put("senderName", senderName.ifBlank { "Friend" })
                    put("preview", preview.take(240))
                }

                postPushPayload(
                    tokens = tokens,
                    recipientUids = cleanRecipients,
                    data = dataObj
                )
            }.onFailure { err ->
                Log.w(TAG, "notifyGameInvite dispatch error: ${err.message}")
            }
        }
    }

    private suspend fun collectRecipientTokens(recipientUids: List<String>): List<String> {
        val tokens = LinkedHashSet<String>()
        val db = FirebaseProvider.getFirestore(appContextRef).getOrNull()
        val preloaded = AppPreloader.usersById.value

        for (uid in recipientUids.take(32)) {
            var foundAny = false
            if (db != null) {
                val snap = runCatching {
                    withTimeoutOrNull(3_000L) {
                        db.collection("users").document(uid).get().await()
                    }
                }.getOrNull()
                if (snap != null && snap.exists()) {
                    val single = snap.getString("fcmToken")?.trim().orEmpty()
                    if (single.isNotBlank()) {
                        tokens.add(single)
                        foundAny = true
                    }
                    val arr = (snap.get("fcmTokens") as? List<*>)
                        ?.mapNotNull { (it as? String)?.trim() }
                        ?.filter { it.isNotBlank() }
                        .orEmpty()
                    if (arr.isNotEmpty()) {
                        tokens.addAll(arr)
                        foundAny = true
                    }
                }
            }
            if (!foundAny) {
                val cached = preloaded[uid]
                if (cached != null) {
                    cached.fcmToken.trim().takeIf { it.isNotBlank() }?.let { tokens.add(it) }
                    cached.fcmTokens.map { it.trim() }.filter { it.isNotBlank() }.forEach { tokens.add(it) }
                }
            }
        }

        // Never send a push back to this exact device token if somehow shared
        cachedLocalToken?.takeIf { it.isNotBlank() }?.let { local ->
            tokens.remove(local)
        }
        return tokens.toList()
    }

    private suspend fun postPushPayload(
        tokens: List<String>,
        recipientUids: List<String>,
        data: JSONObject
    ) {
        val url = resolveDispatchUrl()
        if (url.isBlank() || tokens.isEmpty()) return

        val idToken = runCatching {
            withTimeoutOrNull(2_500L) {
                FirebaseProvider.getAuth(appContextRef).getOrNull()
                    ?.currentUser
                    ?.getIdToken(false)
                    ?.await()
                    ?.token
            }
        }.getOrNull()?.trim().orEmpty()

        val bodyJson = JSONObject().apply {
            put("tokens", JSONArray(tokens))
            put("recipientUids", JSONArray(recipientUids))
            put("data", data)
        }

        val reqBuilder = Request.Builder()
            .url(url)
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
        if (idToken.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer $idToken")
        }

        httpClient.newCall(reqBuilder.build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.w(TAG, "Push dispatch HTTP failure: ${e.message}")
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (!res.isSuccessful) {
                        Log.w(TAG, "Push dispatch non-2xx: HTTP ${res.code}")
                    }
                }
            }
        })
    }
}
