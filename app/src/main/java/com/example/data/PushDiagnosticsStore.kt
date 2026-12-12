package com.example.data

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class PushDiagnosticsSnapshot(
    val currentUid: String = "",
    val currentDisplayName: String = "",
    val fcmToken: String = "",
    val lastTokenSyncAt: Long = 0L,
    val lastTokenSyncStatus: String = "Not synced yet",
    val lastPushAt: Long = 0L,
    val lastPushHttpCode: Int = 0,
    val lastPushResponse: String = "",
    val lastPushRecipients: Int = 0,
    val lastPushError: String = "",
    val lastFcmReceivedAt: Long = 0L,
    val lastFcmType: String = "",
    val lastFcmChatId: String = "",
    val lastFcmMessageId: String = "",
    val lastDoubleTickAt: Long = 0L,
    val lastDoubleTickResult: String = ""
)

/**
 * SharedPreferences-backed (`morgan_push_prefs`) cold-start identity & live push diagnostics store.
 *
 * Persists `current_uid` & `current_display_name` so completely killed-app FCM wakes never bail
 * out with `uid == null`, and records exact `send-push` HTTP codes, server responses, incoming
 * FCM wakes, and double-tick ACK outcomes for the in-app Push Health panel.
 */
object PushDiagnosticsStore {
    const val PREFS_NAME = "morgan_push_prefs"

    private const val KEY_CURRENT_UID = "current_uid"
    private const val KEY_CURRENT_DISPLAY_NAME = "current_display_name"
    private const val KEY_LAST_FCM_TOKEN = "last_fcm_token"
    private const val KEY_LAST_TOKEN_SYNC_AT = "last_token_sync_at"
    private const val KEY_LAST_TOKEN_SYNC_STATUS = "last_token_sync_status"

    private const val KEY_LAST_PUSH_AT = "last_push_at"
    private const val KEY_LAST_PUSH_HTTP_CODE = "last_push_http_code"
    private const val KEY_LAST_PUSH_RESPONSE = "last_push_response"
    private const val KEY_LAST_PUSH_RECIPIENTS = "last_push_recipients"
    private const val KEY_LAST_PUSH_ERROR = "last_push_error"

    private const val KEY_LAST_FCM_RECEIVED_AT = "last_fcm_received_at"
    private const val KEY_LAST_FCM_TYPE = "last_fcm_type"
    private const val KEY_LAST_FCM_CHAT_ID = "last_fcm_chat_id"
    private const val KEY_LAST_FCM_MESSAGE_ID = "last_fcm_message_id"

    private const val KEY_LAST_DOUBLE_TICK_AT = "last_double_tick_at"
    private const val KEY_LAST_DOUBLE_TICK_RESULT = "last_double_tick_result"

    private val _snapshot = MutableStateFlow(PushDiagnosticsSnapshot())
    val snapshot: StateFlow<PushDiagnosticsSnapshot> = _snapshot.asStateFlow()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun refresh(context: Context): PushDiagnosticsSnapshot {
        val snap = readSnapshot(context)
        _snapshot.value = snap
        return snap
    }

    fun readSnapshot(context: Context): PushDiagnosticsSnapshot {
        val p = prefs(context)
        return PushDiagnosticsSnapshot(
            currentUid = p.getString(KEY_CURRENT_UID, "").orEmpty(),
            currentDisplayName = p.getString(KEY_CURRENT_DISPLAY_NAME, "").orEmpty(),
            fcmToken = p.getString(KEY_LAST_FCM_TOKEN, "").orEmpty(),
            lastTokenSyncAt = p.getLong(KEY_LAST_TOKEN_SYNC_AT, 0L),
            lastTokenSyncStatus = p.getString(KEY_LAST_TOKEN_SYNC_STATUS, "Not synced yet").orEmpty(),
            lastPushAt = p.getLong(KEY_LAST_PUSH_AT, 0L),
            lastPushHttpCode = p.getInt(KEY_LAST_PUSH_HTTP_CODE, 0),
            lastPushResponse = p.getString(KEY_LAST_PUSH_RESPONSE, "").orEmpty(),
            lastPushRecipients = p.getInt(KEY_LAST_PUSH_RECIPIENTS, 0),
            lastPushError = p.getString(KEY_LAST_PUSH_ERROR, "").orEmpty(),
            lastFcmReceivedAt = p.getLong(KEY_LAST_FCM_RECEIVED_AT, 0L),
            lastFcmType = p.getString(KEY_LAST_FCM_TYPE, "").orEmpty(),
            lastFcmChatId = p.getString(KEY_LAST_FCM_CHAT_ID, "").orEmpty(),
            lastFcmMessageId = p.getString(KEY_LAST_FCM_MESSAGE_ID, "").orEmpty(),
            lastDoubleTickAt = p.getLong(KEY_LAST_DOUBLE_TICK_AT, 0L),
            lastDoubleTickResult = p.getString(KEY_LAST_DOUBLE_TICK_RESULT, "").orEmpty()
        )
    }

    fun saveCurrentUser(context: Context, uid: String, displayName: String = "") {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return
        runCatching {
            val editor = prefs(context).edit().putString(KEY_CURRENT_UID, cleanUid)
            if (displayName.isNotBlank()) {
                editor.putString(KEY_CURRENT_DISPLAY_NAME, displayName.trim())
            }
            editor.apply()
            _snapshot.value = readSnapshot(context)
        }
    }

    fun clearCurrentUser(context: Context) {
        runCatching {
            prefs(context).edit()
                .remove(KEY_CURRENT_UID)
                .remove(KEY_CURRENT_DISPLAY_NAME)
                .apply()
            _snapshot.value = readSnapshot(context)
        }
    }

    fun getSavedUid(context: Context): String? = runCatching {
        prefs(context).getString(KEY_CURRENT_UID, null)?.trim()?.takeIf { it.isNotBlank() }
    }.getOrNull()

    fun getSavedDisplayName(context: Context): String? = runCatching {
        prefs(context).getString(KEY_CURRENT_DISPLAY_NAME, null)?.trim()?.takeIf { it.isNotBlank() }
    }.getOrNull()

    fun resolveCurrentUid(context: Context): String? {
        val appCtx = context.applicationContext
        return FirebaseProvider.getAuth(appCtx).getOrNull()?.currentUser?.uid?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: getSavedUid(appCtx)
            ?: MorganLiveSyncService.getSavedUid(appCtx)
    }

    fun getSavedToken(context: Context): String? = runCatching {
        prefs(context).getString(KEY_LAST_FCM_TOKEN, null)?.trim()?.takeIf { it.isNotBlank() }
    }.getOrNull()

    fun recordTokenSync(context: Context, token: String, status: String) {
        runCatching {
            val cleanToken = token.trim()
            val editor = prefs(context).edit()
                .putLong(KEY_LAST_TOKEN_SYNC_AT, System.currentTimeMillis())
                .putString(KEY_LAST_TOKEN_SYNC_STATUS, status.take(360))
            // Never wipe a previously valid cached FCM token with an empty string on a transient error
            if (cleanToken.isNotBlank()) {
                editor.putString(KEY_LAST_FCM_TOKEN, cleanToken)
            }
            editor.apply()
            _snapshot.value = readSnapshot(context)
        }
    }

    fun recordOutgoingPush(
        context: Context?,
        httpCode: Int,
        responseBody: String,
        recipientCount: Int,
        error: String = ""
    ) {
        if (context == null) return
        runCatching {
            prefs(context).edit()
                .putLong(KEY_LAST_PUSH_AT, System.currentTimeMillis())
                .putInt(KEY_LAST_PUSH_HTTP_CODE, httpCode)
                .putString(KEY_LAST_PUSH_RESPONSE, responseBody.take(360))
                .putInt(KEY_LAST_PUSH_RECIPIENTS, recipientCount)
                .putString(KEY_LAST_PUSH_ERROR, error.take(320))
                .apply()
            _snapshot.value = readSnapshot(context)
        }
    }

    fun recordIncomingFcm(
        context: Context,
        type: String,
        chatId: String,
        messageId: String
    ) {
        runCatching {
            prefs(context).edit()
                .putLong(KEY_LAST_FCM_RECEIVED_AT, System.currentTimeMillis())
                .putString(KEY_LAST_FCM_TYPE, type.take(40))
                .putString(KEY_LAST_FCM_CHAT_ID, chatId.take(80))
                .putString(KEY_LAST_FCM_MESSAGE_ID, messageId.take(80))
                .apply()
            _snapshot.value = readSnapshot(context)
        }
    }

    fun recordDoubleTickResult(context: Context, result: String) {
        runCatching {
            prefs(context).edit()
                .putLong(KEY_LAST_DOUBLE_TICK_AT, System.currentTimeMillis())
                .putString(KEY_LAST_DOUBLE_TICK_RESULT, result.take(240))
                .apply()
            _snapshot.value = readSnapshot(context)
        }
    }
}
