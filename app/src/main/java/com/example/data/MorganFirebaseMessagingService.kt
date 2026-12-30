package com.example.data

import android.content.Context
import android.os.PowerManager
import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Cold-start safe, high-priority data-only Firebase Cloud Messaging receiver.
 *
 * Works reliably on Android 10–15 when Morgan is completely killed OR while the user is on
 * other apps:
 * 1. Immediately records incoming FCM telemetry in [PushDiagnosticsStore] and acquires a
 *    bounded 15-second `PARTIAL_WAKE_LOCK` so Doze mode cannot freeze the CPU mid-delivery.
 * 2. Guarantees [FirebaseProvider.ensureInitialized] and [AppNotificationManager.init] on cold wake.
 * 3. Posts a WhatsApp-style `MessagingStyle` notification SYNCHRONOUSLY (`showMessageNotificationBlocking`)
 *    BEFORE returning (never un-awaited async coroutines that get frozen on process exit!).
 * 4. Executes a dual-path server-confirmed double-tick (`✓✓`) write (Path A: ~250ms direct
 *    Firestore REST PATCH to the named DB; Path B: Firestore SDK transaction + `waitForPendingWrites()`),
 *    falling back to Android-10-safe [BackgroundDeliveryWorker] if signal drops momentarily.
 */
class MorganFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return
        val appCtx = applicationContext
        FirebaseProvider.ensureInitialized(appCtx)
        PushDispatcher.bindContext(appCtx)
        val uid = PushDiagnosticsStore.resolveCurrentUid(appCtx) ?: return
        runCatching {
            kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                    PushDispatcher.saveFcmTokenBlocking(appCtx, uid, cleanToken)
                    runCatching {
                        com.example.session.DeviceSessionManager.updateFcmToken(
                            context = appCtx,
                            uid = uid,
                            token = cleanToken
                        )
                    }
                }
            }
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        val appCtx = applicationContext
        val data = remoteMessage.data
        val notif = remoteMessage.notification
        if (data.isEmpty() && notif == null) return

        // Acquire short bounded partial wake lock so Android 10-15 Doze doesn't sleep CPU mid-ACK
        val wakeLock = runCatching {
            val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)?.apply {
                setReferenceCounted(false)
                acquire(WAKE_LOCK_TIMEOUT_MS)
            }
        }.getOrNull()

        try {
            val type = data["type"]?.trim()?.lowercase().orEmpty().ifBlank { "chat_message" }
            val chatId = data["chatId"]?.trim().orEmpty()
            val messageId = data["messageId"]?.trim().orEmpty()
            val isTest = data["isTest"]?.equals("true", ignoreCase = true) == true

            // Line 1 telemetry: proves FCM actually woke the device
            PushDiagnosticsStore.recordIncomingFcm(
                context = appCtx,
                type = if (isTest) "test_push" else type,
                chatId = chatId,
                messageId = messageId
            )

            FirebaseProvider.ensureInitialized(appCtx)
            PushDispatcher.bindContext(appCtx)
            AppNotificationManager.init(appCtx)
            com.example.notifications.RichNotificationRenderer.createSmartChannels(appCtx)

            val myUid = PushDiagnosticsStore.resolveCurrentUid(appCtx)

            // Fast inline rendering for smart notifications: ZERO Firestore fetches before notify(),
            // and works for admin self-tests even if senderId matches myUid.
            if (com.example.notifications.RichNotificationRenderer.isSmartNotificationPayload(data)) {
                com.example.notifications.RichNotificationRenderer.showSmartNotification(
                    context = appCtx,
                    data = data,
                    fallbackTitle = notif?.title,
                    fallbackBody = notif?.body,
                    currentUid = myUid
                )
                return
            }

            if (type == "app_update" && (data["versionCode"]?.toIntOrNull() ?: 0) <= com.example.BuildConfig.VERSION_CODE) return

            // Silent remote logout push: check BEFORE self-sender filter because it originates from the same UID on another device.
            if (type == "session_revoked") {
                val targetSessionId = data["targetSessionId"]?.trim().orEmpty()
                    .ifBlank { data["sessionId"]?.trim().orEmpty() }
                val localSessionId = com.example.session.DeviceSessionManager.getOrCreateSessionId(appCtx)
                if (targetSessionId.isNotBlank() && targetSessionId == localSessionId) {
                    val revokedBy = data["revokedByDeviceName"]?.trim().orEmpty()
                        .ifBlank { data["deviceName"]?.trim().orEmpty() }
                    runCatching {
                        kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                            kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                                com.example.session.DeviceSessionManager.performLocalRemoteLogoutCleanup(
                                    context = appCtx,
                                    reasonDeviceName = revokedBy
                                )
                            }
                        }
                    }
                }
                return
            }

            if (myUid.isNullOrBlank()) {
                if (type == "app_update" && data["versionCode"]?.toIntOrNull()?.let { it > 0 } == true) {
                    AppNotificationManager.showAppUpdateNotification(appCtx, data["versionName"].orEmpty())
                    return
                }
                PushDiagnosticsStore.recordDoubleTickResult(appCtx, "Skipped: no saved UID")
                return
            }

            val senderId = data["senderId"]?.trim().orEmpty()
            // Ignore self-authored pushes UNLESS this is an explicit Push Diagnostics self-test
            if (!isTest && type != "app_update" && senderId.isNotBlank() && senderId == myUid) return

            val senderName = data["senderName"]?.trim().orEmpty()
                .ifBlank { notif?.title?.trim().orEmpty() }
                .ifBlank { "Morgan Friend" }
            val previewRaw = data["preview"]?.trim().orEmpty()
                .ifBlank { data["body"]?.trim().orEmpty() }
                .ifBlank { notif?.body?.trim().orEmpty() }
            val mediaType = data["mediaType"]?.trim()?.lowercase().orEmpty()

            when (type) {
                "chat_message" -> {
                    val groupName = data["groupName"]?.trim().orEmpty()
                    val isGroup = data["isGroup"]?.equals("true", ignoreCase = true) == true
                    val senderPhotoUrl = data["senderPhotoUrl"]?.trim().orEmpty()
                    val payloadSentAtMs = data["sentAtMs"]?.toLongOrNull()?.takeIf { it > 0L }
                        ?: data["timestamp"]?.toLongOrNull()?.takeIf { it > 0L }
                        ?: 0L
                    // Prefer Google FCM server clock (`remoteMessage.sentTime`) for seen/stale checks so
                    // clock skew between sender and receiver devices never silently drops live alerts.
                    val serverSentAtMs = remoteMessage.sentTime.takeIf { it > 0L } ?: payloadSentAtMs
                    val now = if (serverSentAtMs > 0L) serverSentAtMs else System.currentTimeMillis()

                    val isChatLockedLocally = chatId.isNotBlank() &&
                        ChatLockManager.isChatLockedLocally(appCtx, myUid, chatId)
                    val displayPreview = if (isChatLockedLocally && !isTest) {
                        "New message in a locked chat"
                    } else {
                        previewRaw.ifBlank {
                            when (mediaType) {
                                "image" -> "📷 Photo"
                                "video" -> "🎥 Video"
                                "video_note" -> "Sent a video message"
                                "album" -> "🖼️ Media Album"
                                "audio" -> "🎤 Voice note"
                                "poll" -> "📊 Poll"
                                else -> "New message"
                            }
                        }
                    }

                    // Step 1: 4-part suppression gate BEFORE posting any heads-up notification:
                    // (1) Self-authored message already filtered above (unless isTest)
                    // (2) User is currently viewing this exact chat in the foreground
                    // (3) Message ID already recorded as seen (or read cursor well past serverSentAtMs)
                    // (4) Stale delayed push (> 3 min old) after user already opened app/chat since serverSentAtMs
                    val isInActiveChat = ActiveChatTracker.isViewingChatInForeground(chatId) ||
                        AppLifecycleTracker.isViewingChatInForeground(chatId)
                    val isAlreadySeen = chatId.isNotBlank() &&
                        ActiveChatTracker.hasSeenMessage(appCtx, chatId, messageId, serverSentAtMs)
                    val isStaleDelayed = chatId.isNotBlank() &&
                        ActiveChatTracker.isStaleAfterAppOrChatOpen(appCtx, chatId, serverSentAtMs)
                    val isMuted = chatId.isNotBlank() && AppPreloader.isChatMutedLocally(appCtx, chatId)
                    val shouldSuppress = !isTest && (isInActiveChat || isAlreadySeen || isStaleDelayed || isMuted)

                    if (chatId.isNotBlank() && !shouldSuppress) {
                        if (!isTest) {
                            NotificationWatcher.recordExternalPushWatermark(appCtx, myUid, chatId, now)
                        }
                        AppNotificationManager.showMessageNotificationBlocking(
                            context = appCtx,
                            chatId = chatId,
                            senderName = senderName,
                            previewText = displayPreview,
                            senderUid = senderId,
                            senderPhotoUrl = senderPhotoUrl,
                            isGroup = isGroup,
                            groupName = groupName,
                            timestampMs = now,
                            forceSystemAlert = isTest
                        )
                    } else if (!isTest && shouldSuppress) {
                        Log.d(
                            TAG,
                            "Suppressed push for chat=$chatId msg=$messageId (inChat=$isInActiveChat seen=$isAlreadySeen stale=$isStaleDelayed muted=$isMuted)"
                        )
                    }

                    // Step 2: Dual-Path Server-Confirmed Double-Tick (✓✓) — REST PATCH (~250ms) + SDK flush fallback
                    if (!isTest && chatId.isNotBlank() && messageId.isNotBlank()) {
                        val ackResult = FastDeliveryAckEngine.acknowledgeDeliveryBlocking(
                            context = appCtx,
                            chatId = chatId,
                            messageId = messageId,
                            myUid = myUid,
                            isGroupHint = isGroup
                        )
                        PushDiagnosticsStore.recordDoubleTickResult(appCtx, ackResult.summary)
                        if (!ackResult.success) {
                            BackgroundDeliveryWorker.enqueueImmediateMessageDelivery(
                                context = appCtx,
                                chatId = chatId,
                                messageId = messageId,
                                myUid = myUid,
                                isGroup = isGroup
                            )
                        }
                    } else if (isTest) {
                        PushDiagnosticsStore.recordDoubleTickResult(appCtx, "OK (Self-test alert shown)")
                    }

                    // Step 3: Silently persist incoming message preview into local offline snapshot
                    // so the next cold start paints the new message on Frame 0 with zero syncing pills.
                    if (!isTest && chatId.isNotBlank()) {
                        runCatching {
                            kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                                OfflineSnapshotStore.upsertIncomingMessageSnapshot(
                                    context = appCtx,
                                    uid = myUid,
                                    chatId = chatId,
                                    messageId = messageId,
                                    senderId = senderId,
                                    senderName = senderName,
                                    senderPhotoUrl = senderPhotoUrl,
                                    isGroup = isGroup,
                                    groupName = groupName,
                                    previewText = displayPreview,
                                    mediaType = mediaType,
                                    timestampMs = now
                                )
                            }
                        }
                    }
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
                        "tictactoe", "ttt" -> AppNotificationManager.showTicTacToeRoomNotification(
                            roomCode = roomCode,
                            title = "✕○ Tic Tac Toe Invite from $senderName",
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

                "chat_request", "chat_request_accepted", "new_follower" -> {
                    val title = data["title"]?.trim().orEmpty().ifBlank {
                        when (type) {
                            "chat_request" -> "New Chat Request"
                            "chat_request_accepted" -> "Request Accepted"
                            else -> "New Follower"
                        }
                    }
                    val body = previewRaw.ifBlank {
                        when (type) {
                            "chat_request" -> "$senderName sent you a chat request"
                            "chat_request_accepted" -> "$senderName accepted your chat request"
                            else -> "$senderName started following you"
                        }
                    }
                    val senderPhotoUrl = data["senderPhotoUrl"]?.trim().orEmpty()
                    AppNotificationManager.showMessageNotificationBlocking(
                        context = appCtx,
                        chatId = "morgan_social_${type}_$senderId",
                        senderName = title,
                        previewText = body,
                        senderUid = senderId.ifBlank { "morgan_social" },
                        senderPhotoUrl = senderPhotoUrl,
                        forceSystemAlert = true
                    )
                }

                "incoming_call" -> {
                    val callId = data["callId"]?.trim().orEmpty()
                    val callType = data["callType"]?.trim()?.lowercase().orEmpty().ifBlank { "voice" }
                    val remoteLocked = data["isLocked"]?.equals("true", ignoreCase = true) == true
                    val isChatLockedLocally = chatId.isNotBlank() &&
                        ChatLockManager.isChatLockedLocally(appCtx, myUid, chatId)
                    val masked = remoteLocked || isChatLockedLocally
                    val title = if (masked) "Incoming call" else "Incoming ${if (callType == "video") "video" else "voice"} call"
                    val body = if (masked) "Incoming call • Locked chat" else "$senderName is calling you"
                    val senderPhotoUrl = if (masked) "" else data["senderPhotoUrl"]?.trim().orEmpty()
                    AppNotificationManager.showIncomingCallNotification(
                        context = appCtx,
                        callId = callId,
                        chatId = chatId,
                        callerName = title,
                        body = body,
                        callerUid = senderId.ifBlank { "morgan_call" },
                        callerPhotoUrl = senderPhotoUrl,
                        isVideo = callType == "video" && !masked
                    )
                }

                "app_update" -> {
                    val versionName = data["versionName"]?.trim().orEmpty()
                    AppNotificationManager.showAppUpdateNotification(appCtx, versionName)
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "onMessageReceived error: ${t.message}", t)
            PushDiagnosticsStore.recordDoubleTickResult(appCtx, "FCM error: ${t.message}")
        } finally {
            runCatching {
                if (wakeLock != null && wakeLock.isHeld) {
                    wakeLock.release()
                }
            }
        }
    }

    companion object {
        private const val TAG = "MorganFcmService"
        private const val WAKE_LOCK_TAG = "morgan:fcm_delivery"
        private const val WAKE_LOCK_TIMEOUT_MS = 15_000L
    }
}
