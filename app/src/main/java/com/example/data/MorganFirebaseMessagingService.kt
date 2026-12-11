package com.example.data

import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import java.util.concurrent.TimeUnit

/**
 * High-priority data-only Firebase Cloud Messaging receiver.
 *
 * Wakes Morgan even when swiped away from Android's Recents menu to:
 * 1. Immediately write `deliveredTo.{myUid}`, `deliveredAt`, and `status = "delivered"` (✓✓)
 *    to Firestore (with an expedited WorkManager fallback if network is flaky).
 * 2. Display rich `MessagingStyle` heads-up notifications with inline Reply & Mark as Read
 *    actions (respecting active open chat & locally cached muted chats) or game invite alerts.
 */
class MorganFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return
        val appCtx = applicationContext
        FirebaseProvider.ensureInitialized(appCtx)
        val uid = FirebaseProvider.getAuth(appCtx).getOrNull()?.currentUser?.uid?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: MorganLiveSyncService.getSavedUid(appCtx)
            ?: return
        PushDispatcher.saveFcmToken(appCtx, uid, cleanToken)
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        val data = remoteMessage.data
        if (data.isEmpty()) return

        val appCtx = applicationContext
        FirebaseProvider.ensureInitialized(appCtx)
        AppNotificationManager.init(appCtx)

        val myUid = FirebaseProvider.getAuth(appCtx).getOrNull()?.currentUser?.uid?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: MorganLiveSyncService.getSavedUid(appCtx)
            ?: return

        val type = data["type"]?.trim()?.lowercase().orEmpty().ifBlank { "chat_message" }
        val senderId = data["senderId"]?.trim().orEmpty()
        if (senderId.isNotBlank() && senderId == myUid) return

        val senderName = data["senderName"]?.trim().orEmpty().ifBlank { "Morgan Friend" }
        val previewRaw = data["preview"]?.trim().orEmpty()
        val mediaType = data["mediaType"]?.trim()?.lowercase().orEmpty()

        when (type) {
            "chat_message" -> {
                val chatId = data["chatId"]?.trim().orEmpty()
                val messageId = data["messageId"]?.trim().orEmpty()
                val groupName = data["groupName"]?.trim().orEmpty()
                val isGroup = data["isGroup"]?.equals("true", ignoreCase = true) == true
                val senderPhotoUrl = data["senderPhotoUrl"]?.trim().orEmpty()
                val now = System.currentTimeMillis()

                // Step 1: Instant Background Double-Tick Sync (✓✓) even while Morgan is closed
                if (chatId.isNotBlank() && messageId.isNotBlank()) {
                    val syncedDirectly = tryFastDeliveryAck(chatId, messageId, myUid, now)
                    if (!syncedDirectly) {
                        BackgroundDeliveryWorker.enqueueImmediateMessageDelivery(appCtx, chatId, messageId)
                    }
                }

                if (chatId.isBlank()) return

                // Step 2: Skip alert ONLY if currently viewing this exact chat in foreground OR muted
                if (AppNotificationManager.isAppInForeground &&
                    AppNotificationManager.currentlyOpenChatId == chatId
                ) {
                    return
                }
                if (AppPreloader.isChatMutedLocally(appCtx, chatId)) {
                    return
                }

                // Update persisted watermark so re-attaching Firestore listeners won't duplicate this alert
                NotificationWatcher.recordExternalPushWatermark(appCtx, myUid, chatId, now)

                val displayPreview = previewRaw.ifBlank {
                    when (mediaType) {
                        "image" -> "📷 Photo"
                        "video" -> "🎥 Video"
                        "album" -> "🖼️ Media Album"
                        "audio" -> "🎤 Voice note"
                        "poll" -> "📊 Poll"
                        else -> "New message"
                    }
                }

                AppNotificationManager.showMessageNotification(
                    chatId = chatId,
                    senderName = senderName,
                    previewText = displayPreview,
                    senderUid = senderId,
                    senderPhotoUrl = senderPhotoUrl,
                    isGroup = isGroup,
                    groupName = groupName,
                    timestampMs = now
                )
            }

            "game_invite" -> {
                val roomCode = data["roomCode"]?.trim()?.uppercase().orEmpty()
                if (roomCode.isBlank()) return
                val gameType = data["gameType"]?.trim()?.lowercase().orEmpty()
                val body = previewRaw.ifBlank { "Jump straight into room #$roomCode" }
                when (gameType) {
                    "snakes", "snakes_ladders" -> AppNotificationManager.showSnakesRoomNotification(
                        roomCode = roomCode,
                        title = "🐍 Snakes & Ladders Invite from $senderName",
                        body = body
                    )
                    "chess" -> AppNotificationManager.showChessRoomNotification(
                        roomCode = roomCode,
                        title = "♟️ Chess Invite from $senderName",
                        body = body
                    )
                    "dots", "dots_boxes" -> AppNotificationManager.showDotsRoomNotification(
                        roomCode = roomCode,
                        title = "✏️ Dots & Boxes Invite from $senderName",
                        body = body
                    )
                    else -> AppNotificationManager.showLudoRoomNotification(
                        roomCode = roomCode,
                        title = "$senderName invited you to Ludo",
                        body = body,
                        modeLabel = "Live Match",
                        isJoinAlert = false
                    )
                }
            }
        }
    }

    /**
     * Bounded 5-second transactional Firestore write updating `deliveredTo.{myUid}`, `deliveredAt`,
     * and `status = "delivered"` (strictly without downgrading `"read"`).
     */
    private fun tryFastDeliveryAck(
        chatId: String,
        messageId: String,
        myUid: String,
        now: Long
    ): Boolean {
        return try {
            val db = FirebaseProvider.getFirestore(applicationContext).getOrNull() ?: return false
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
            }

            Tasks.await(task, 5L, TimeUnit.SECONDS)
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Fast FCM delivery ack timed out / failed for $chatId/$messageId: ${t.message}")
            false
        }
    }

    companion object {
        private const val TAG = "MorganFcmService"
    }
}
