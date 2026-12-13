package com.example.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.RemoteInput
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles interactive WhatsApp-style notification shade actions cleanly even on cold wakes:
 * - Inline Quick Reply (`ACTION_INLINE_REPLY`) -> sends message to Firestore named DB, fires
 *   `PushDispatcher`, and updates the stacked `MessagingStyle` notification with "You: <reply>".
 * - Mark as Read (`ACTION_MARK_READ`) -> advances read cursor + `readBy.{uid}` / `status = "read"`
 *   on Firestore named DB and dismisses notification + clears unread buffer.
 * - Dismiss Ludo Invite (`ACTION_DISMISS_LUDO`) -> cancels the Ludo room notification.
 */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appCtx = context.applicationContext
        AppNotificationManager.init(appCtx)

        when (action) {
            ACTION_INLINE_REPLY -> {
                val chatId = intent.getStringExtra(AppNotificationManager.EXTRA_OPEN_CHAT_ID)
                    ?.trim().orEmpty()
                if (chatId.isBlank()) return
                val replyText = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(KEY_INLINE_REPLY_TEXT)
                    ?.toString()
                    ?.trim()
                    .orEmpty()
                if (replyText.isBlank()) return

                val pendingResult = goAsync()
                receiverScope.launch {
                    try {
                        FirebaseProvider.ensureInitialized(appCtx)
                        PushDispatcher.bindContext(appCtx)
                        val user = FirebaseProvider.getAuth(appCtx).getOrNull()?.currentUser
                            ?: runCatching { Firebase.auth.currentUser }.getOrNull()
                        val uid = user?.uid?.trim()?.takeIf { it.isNotBlank() }
                            ?: PushDiagnosticsStore.resolveCurrentUid(appCtx).orEmpty()
                        if (uid.isNotBlank()) {
                            val senderName = user?.displayName?.trim()?.takeIf { it.isNotBlank() }
                                ?: PushDiagnosticsStore.getSavedDisplayName(appCtx)
                                ?: user?.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                                ?: "You"
                            val repo = ChatRepository(appCtx)
                            val sendRes = repo.sendRichMessage(
                                chatId = chatId,
                                senderId = uid,
                                senderName = senderName,
                                type = MessageType.TEXT,
                                text = replyText
                            )
                            if (sendRes.isSuccess) {
                                FeedbackManager.init(appCtx)
                                FeedbackManager.playMessageSent()
                                AppNotificationManager.appendOwnReplyToNotificationSuspend(
                                    chatId = chatId,
                                    replyText = replyText
                                )
                            } else {
                                Log.w(TAG, "Inline reply send failed: ${sendRes.exceptionOrNull()?.message}")
                                AppNotificationManager.cancelChatNotification(chatId)
                            }
                        } else {
                            AppNotificationManager.cancelChatNotification(chatId)
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Inline reply error", e)
                        AppNotificationManager.cancelChatNotification(chatId)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            ACTION_MARK_READ -> {
                val chatId = intent.getStringExtra(AppNotificationManager.EXTRA_OPEN_CHAT_ID)
                    ?.trim().orEmpty()
                if (chatId.isBlank()) return
                ActiveChatTracker.markChatRead(appCtx, chatId, System.currentTimeMillis())
                AppNotificationManager.cancelChatNotification(chatId)
                val pendingResult = goAsync()
                receiverScope.launch {
                    try {
                        FirebaseProvider.ensureInitialized(appCtx)
                        val uid = PushDiagnosticsStore.resolveCurrentUid(appCtx).orEmpty()
                        if (uid.isNotBlank()) {
                            ChatRepository(appCtx).markChatRead(chatId, uid, System.currentTimeMillis())
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Mark read action error", e)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            ACTION_DISMISS_LUDO -> {
                val roomCode = intent.getStringExtra(AppNotificationManager.EXTRA_OPEN_LUDO_ROOM)
                    ?.trim().orEmpty()
                if (roomCode.isNotBlank()) {
                    AppNotificationManager.cancelLudoNotification(roomCode)
                }
            }
        }
    }

    companion object {
        private const val TAG = "NotifActionReceiver"
        const val ACTION_INLINE_REPLY = "com.example.action.NOTIFICATION_INLINE_REPLY"
        const val ACTION_MARK_READ = "com.example.action.NOTIFICATION_MARK_READ"
        const val ACTION_DISMISS_LUDO = "com.example.action.NOTIFICATION_DISMISS_LUDO"
        const val KEY_INLINE_REPLY_TEXT = "key_inline_reply_text"

        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
