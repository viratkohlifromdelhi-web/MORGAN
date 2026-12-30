package com.example.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.transform.CircleCropTransformation
import com.example.MainActivity
import com.example.R
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class InAppBannerKind {
    CHAT_MESSAGE,
    LUDO_INVITE,
    SNAKES_INVITE,
    CHESS_INVITE,
    DOTS_INVITE,
    STRIKE_INVITE,
    TICTACTOE_INVITE
}

data class InAppNotificationBanner(
    val id: String,
    val kind: InAppBannerKind,
    val title: String,
    val body: String,
    val badgeLabel: String,
    val avatarUrl: String = "",
    val chatId: String? = null,
    val roomCode: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Centralized Android notification & in-app heads-up manager for Morgan Chat and Ludo.
 *
 * - Background/locked:
 *   - Chat messages use crisp monochrome `ic_stat_morgan`, real circular sender avatar (or custom
 *     terracotta-gold monogram ring), `MessagingStyle` stacked conversation history, Inline Quick
 *     Reply (`RemoteInput`), Mark as Read, and clean group summary bundling.
 *   - Ludo invites use crisp `ic_stat_ludo`, custom obsidian-gold `DecoratedCustomViewStyle`
 *     Game Invite Card (`RemoteViews`), custom 4-quadrant Ludo emblem, and Join Match / Dismiss actions.
 * - Foreground (on another chat or tab):
 *   - Emits a sleek animated Obsidian-Glass floating heads-up banner (`inAppBannerFlow`) with
 *     instant crisp feedback and one-tap jump-to-chat / join-Ludo navigation.
 */
object AppNotificationManager {
    const val CHANNEL_CHAT_MESSAGES = "morgan_chat_alerts_v2"
    private const val LEGACY_CHANNEL_CHAT_MESSAGES = "morgan_chat_messages"
    const val CHANNEL_LUDO_REQUESTS = "morgan_ludo_requests"
    const val CHANNEL_INCOMING_CALLS = "morgan_incoming_calls_v1"
    const val CHANNEL_ACTIVE_CALL = "morgan_active_call_v1"
    const val CHANNEL_LIVE_SYNC = "morgan_live_sync"
    const val LIVE_SYNC_NOTIFICATION_ID = 9_101
    const val ACTIVE_CALL_NOTIFICATION_ID = 9_401

    const val EXTRA_OPEN_CHAT_ID = "open_chat_id"
    const val EXTRA_OPEN_CALL_ID = "open_call_id"
    const val EXTRA_OPEN_CALL_CHAT_ID = "open_call_chat_id"
    const val EXTRA_OPEN_LUDO_ROOM = "open_ludo_room"
    const val EXTRA_OPEN_SNAKES_ROOM = "open_snakes_room"
    const val EXTRA_OPEN_CHESS_ROOM = "open_chess_room"
    const val EXTRA_OPEN_DOTS_ROOM = "open_dots_room"
    const val EXTRA_OPEN_STRIKE_ROOM = "open_strike_room"
    const val EXTRA_OPEN_TICTACTOE_ROOM = "open_tictactoe_room"
    const val EXTRA_OPEN_APPROVED_UPDATE = "open_approved_update"

    private const val GROUP_KEY_MORGAN_CHAT = "morgan_chat_group"
    private const val UNREAD_NOTIF_PREFS = "morgan_unread_notifs"
    private const val SUMMARY_CHAT_NOTIFICATION_ID = 9_999
    private const val MORGAN_TERRACOTTA_COLOR = 0xFFE86A33.toInt()
    private const val MORGAN_LUDO_GOLD_COLOR = 0xFFF5B041.toInt()
    private const val MAX_STACKED_MESSAGES = 6

    private data class CachedThreadMessage(
        val senderKey: String,
        val senderName: String,
        val text: String,
        val timestampMs: Long,
        val isSelf: Boolean = false
    )

    private data class CachedThreadMeta(
        val title: String,
        val isGroup: Boolean,
        val groupName: String,
        val senderPhotoUrl: String
    )

    private val notifScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val chatHistory = ConcurrentHashMap<String, MutableList<CachedThreadMessage>>()
    private val chatMeta = ConcurrentHashMap<String, CachedThreadMeta>()
    private val activeChatNotifIds = ConcurrentHashMap.newKeySet<String>()

    private const val MAX_QUEUED_IN_APP_BANNERS = 5
    private const val BANNER_QUEUE_GAP_MS = 220L

    private val bannerQueueLock = Any()
    private val inAppBannerQueue = ArrayDeque<InAppNotificationBanner>()
    private var bannerAdvanceJob: kotlinx.coroutines.Job? = null

    private val _inAppBanner = MutableStateFlow<InAppNotificationBanner?>(null)
    val inAppBannerFlow: StateFlow<InAppNotificationBanner?> = _inAppBanner.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    var currentlyOpenChatId: String? = null
        private set

    @Volatile
    var currentlyOpenLudoRoomCode: String? = null
        private set

    @Volatile
    var currentlyOpenSnakesRoomCode: String? = null
        private set

    @Volatile
    var currentlyOpenChessRoomCode: String? = null
        private set

    @Volatile
    var currentlyOpenDotsRoomCode: String? = null
        private set

    @Volatile
    var currentlyOpenStrikeRoomCode: String? = null
    var currentlyOpenTicTacToeRoomCode: String? = null
        private set

    @Volatile
    var isAppInForeground: Boolean = false
        private set

    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        ensureChannels(ctx)
        cancelLiveSyncNotification(ctx)
    }

    private fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val defaultSound = runCatching {
                android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)
            }.getOrNull()
            val soundAttrs = android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val chatChannel = NotificationChannel(
                CHANNEL_CHAT_MESSAGES,
                "Chat Messages",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "High-priority direct message and group chat heads-up alerts"
                enableVibration(true)
                enableLights(true)
                lightColor = MORGAN_TERRACOTTA_COLOR
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                setShowBadge(true)
                if (defaultSound != null) {
                    setSound(defaultSound, soundAttrs)
                }
            }
            val ludoChannel = NotificationChannel(
                CHANNEL_LUDO_REQUESTS,
                "Game Invites & Rooms",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Ludo, Snakes, Chess, and Dots & Boxes room invites"
                enableVibration(true)
                enableLights(true)
                lightColor = MORGAN_LUDO_GOLD_COLOR
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                setShowBadge(true)
                if (defaultSound != null) {
                    setSound(defaultSound, soundAttrs)
                }
            }
            val incomingCallChannel = NotificationChannel(
                CHANNEL_INCOMING_CALLS,
                "Incoming Calls",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "High-priority alerts for 1-on-1 voice and video calls"
                enableVibration(true)
                enableLights(true)
                lightColor = 0xFF10B981.toInt()
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
                setShowBadge(true)
                val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE) ?: defaultSound
                if (ringtoneUri != null) {
                    setSound(
                        ringtoneUri,
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                }
            }
            val activeCallChannel = NotificationChannel(
                CHANNEL_ACTIVE_CALL,
                "Active Call",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Ongoing voice or video call status and controls"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
            manager.createNotificationChannel(chatChannel)
            manager.createNotificationChannel(ludoChannel)
            manager.createNotificationChannel(incomingCallChannel)
            manager.createNotificationChannel(activeCallChannel)
            // Clean up legacy always-on foreground sync channel so upgrading users never see a sticky notification
            runCatching { manager.deleteNotificationChannel(CHANNEL_LIVE_SYNC) }
            runCatching { manager.deleteNotificationChannel(LEGACY_CHANNEL_CHAT_MESSAGES) }
        }
    }

    fun cancelLiveSyncNotification(context: Context) {
        val ctx = context.applicationContext
        runCatching {
            NotificationManagerCompat.from(ctx).cancel(LIVE_SYNC_NOTIFICATION_ID)
        }
    }

    fun setAppInForeground(inForeground: Boolean) {
        isAppInForeground = inForeground
        if (!inForeground) {
            currentlyOpenChatId = null
        }
    }

    fun setCurrentlyOpenChat(chatId: String?) {
        currentlyOpenChatId = chatId?.takeIf { it.isNotBlank() }
        AppLifecycleTracker.setActiveChat(currentlyOpenChatId)
        val openId = currentlyOpenChatId
        if (!openId.isNullOrBlank()) {
            cancelChatNotification(openId)
            clearInAppBannersMatching { it.chatId == openId }
        }
    }

    fun setCurrentlyOpenLudoRoom(roomCode: String?) {
        currentlyOpenLudoRoomCode = roomCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        val openCode = currentlyOpenLudoRoomCode
        if (!openCode.isNullOrBlank()) {
            cancelLudoNotification(openCode)
            clearInAppBannersMatching { it.roomCode == openCode }
        }
    }

    fun setCurrentlyOpenSnakesRoom(roomCode: String?) {
        currentlyOpenSnakesRoomCode = roomCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        val openCode = currentlyOpenSnakesRoomCode
        if (!openCode.isNullOrBlank()) {
            cancelSnakesNotification(openCode)
            clearInAppBannersMatching { it.roomCode == openCode }
        }
    }

    fun setCurrentlyOpenChessRoom(roomCode: String?) {
        currentlyOpenChessRoomCode = roomCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        val openCode = currentlyOpenChessRoomCode
        if (!openCode.isNullOrBlank()) {
            cancelChessNotification(openCode)
            clearInAppBannersMatching { it.roomCode == openCode }
        }
    }

    fun setCurrentlyOpenDotsRoom(roomCode: String?) {
        currentlyOpenDotsRoomCode = roomCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        val openCode = currentlyOpenDotsRoomCode
        if (!openCode.isNullOrBlank()) {
            cancelDotsNotification(openCode)
            clearInAppBannersMatching { it.roomCode == openCode }
        }
    }

    fun setCurrentlyOpenStrikeRoom(roomCode: String?) {
        currentlyOpenStrikeRoomCode = roomCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        val openCode = currentlyOpenStrikeRoomCode
        if (!openCode.isNullOrBlank()) {
            cancelStrikePitchNotification(openCode)
            clearInAppBannersMatching { it.roomCode == openCode }
        }
    }

    fun setCurrentlyOpenTicTacToeRoom(roomCode: String?) {
        currentlyOpenTicTacToeRoomCode = roomCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        val openCode = currentlyOpenTicTacToeRoomCode
        if (!openCode.isNullOrBlank()) {
            cancelTicTacToeNotification(openCode)
            clearInAppBannersMatching { it.roomCode == openCode }
        }
    }

    fun clearActiveScreenState() {
        currentlyOpenChatId = null
        AppLifecycleTracker.setActiveChat(null)
        currentlyOpenLudoRoomCode = null
        currentlyOpenSnakesRoomCode = null
        currentlyOpenChessRoomCode = null
        currentlyOpenDotsRoomCode = null
        currentlyOpenStrikeRoomCode = null
        currentlyOpenTicTacToeRoomCode = null
        clearAllInAppBanners()
    }

    private fun enqueueInAppBanner(banner: InAppNotificationBanner) {
        synchronized(bannerQueueLock) {
            val active = _inAppBanner.value
            if (active == null && bannerAdvanceJob?.isActive != true) {
                _inAppBanner.value = banner
                return
            }
            if (active?.id == banner.id || inAppBannerQueue.any { it.id == banner.id }) {
                return
            }
            if (inAppBannerQueue.size >= MAX_QUEUED_IN_APP_BANNERS) {
                inAppBannerQueue.removeFirst()
            }
            inAppBannerQueue.addLast(banner)
        }
    }

    private fun clearInAppBannersMatching(predicate: (InAppNotificationBanner) -> Boolean) {
        val shouldAdvance: Boolean
        synchronized(bannerQueueLock) {
            inAppBannerQueue.removeAll(predicate)
            val current = _inAppBanner.value
            if (current != null && predicate(current)) {
                _inAppBanner.value = null
                shouldAdvance = inAppBannerQueue.isNotEmpty()
            } else {
                shouldAdvance = false
            }
        }
        if (shouldAdvance) {
            scheduleNextQueuedBanner()
        }
    }

    private fun clearAllInAppBanners() {
        synchronized(bannerQueueLock) {
            bannerAdvanceJob?.cancel()
            bannerAdvanceJob = null
            inAppBannerQueue.clear()
            _inAppBanner.value = null
        }
    }

    private fun scheduleNextQueuedBanner() {
        synchronized(bannerQueueLock) {
            if (bannerAdvanceJob?.isActive == true || inAppBannerQueue.isEmpty()) return
            bannerAdvanceJob = notifScope.launch {
                kotlinx.coroutines.delay(BANNER_QUEUE_GAP_MS)
                synchronized(bannerQueueLock) {
                    bannerAdvanceJob = null
                    if (_inAppBanner.value == null && inAppBannerQueue.isNotEmpty()) {
                        _inAppBanner.value = inAppBannerQueue.removeFirst()
                    }
                }
            }
        }
    }

    fun dismissInAppBanner(bannerId: String? = null) {
        val shouldAdvance: Boolean
        synchronized(bannerQueueLock) {
            val current = _inAppBanner.value ?: return
            if (bannerId != null && current.id != bannerId) return
            _inAppBanner.value = null
            shouldAdvance = inAppBannerQueue.isNotEmpty()
        }
        if (shouldAdvance) {
            scheduleNextQueuedBanner()
        }
    }

    fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun isEffectivelyInForeground(): Boolean =
        AppLifecycleTracker.isAppInForeground && isAppInForeground

    private fun loadPersistedUnreadMessages(ctx: Context, chatId: String): MutableList<CachedThreadMessage> {
        val out = mutableListOf<CachedThreadMessage>()
        runCatching {
            val raw = ctx.getSharedPreferences(UNREAD_NOTIF_PREFS, Context.MODE_PRIVATE)
                .getString("msgs_$chatId", null)
                ?.takeIf { it.isNotBlank() }
                ?: return out
            val arr = org.json.JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    CachedThreadMessage(
                        senderKey = o.optString("k"),
                        senderName = o.optString("n"),
                        text = o.optString("t"),
                        timestampMs = o.optLong("ts", System.currentTimeMillis()),
                        isSelf = o.optBoolean("s", false)
                    )
                )
            }
        }
        return out
    }

    private fun persistUnreadMessages(ctx: Context, chatId: String, list: List<CachedThreadMessage>) {
        runCatching {
            val arr = org.json.JSONArray()
            list.takeLast(MAX_STACKED_MESSAGES).forEach { msg ->
                arr.put(
                    org.json.JSONObject().apply {
                        put("k", msg.senderKey)
                        put("n", msg.senderName)
                        put("t", msg.text)
                        put("ts", msg.timestampMs)
                        put("s", msg.isSelf)
                    }
                )
            }
            ctx.getSharedPreferences(UNREAD_NOTIF_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString("msgs_$chatId", arr.toString())
                .apply()
        }
    }

    private fun clearPersistedUnreadMessages(ctx: Context, chatId: String) {
        runCatching {
            ctx.getSharedPreferences(UNREAD_NOTIF_PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove("msgs_$chatId")
                .apply()
        }
    }

    /**
     * Synchronous / cold-process-safe notification display called directly from
     * `MorganFirebaseMessagingService.onMessageReceived()`. Guarantees `NotificationManagerCompat.notify()`
     * completes BEFORE `onMessageReceived()` returns so Android cannot freeze the process mid-flight.
     */
    fun showMessageNotificationBlocking(
        context: Context,
        chatId: String,
        senderName: String,
        previewText: String,
        senderUid: String = "",
        senderPhotoUrl: String = "",
        isGroup: Boolean = false,
        groupName: String = "",
        timestampMs: Long = System.currentTimeMillis(),
        forceSystemAlert: Boolean = false
    ) {
        val ctx = context.applicationContext
        appContext = ctx
        ensureChannels(ctx)
        if (chatId.isBlank()) return
        if (!forceSystemAlert && (
                ActiveChatTracker.isViewingChatInForeground(chatId) ||
                    AppLifecycleTracker.isViewingChatInForeground(chatId)
                )
        ) return

        val safeSender = senderName.trim().ifBlank { "New Message" }
        val safeGroup = groupName.trim()
        val displayTitle = if (isGroup && safeGroup.isNotBlank() && !safeSender.contains(safeGroup)) {
            "$safeSender · $safeGroup"
        } else {
            safeSender
        }
        val safeBody = previewText.trim().ifBlank { "Sent a message" }
        val safeTs = if (timestampMs > 0L) timestampMs else System.currentTimeMillis()

        if (!forceSystemAlert && isEffectivelyInForeground()) {
            val bannerId = "msg_${chatId}_$safeTs"
            FeedbackManager.playMessageReceived(serverMessageId = bannerId, conversationId = chatId)
            enqueueInAppBanner(
                InAppNotificationBanner(
                id = bannerId,
                kind = InAppBannerKind.CHAT_MESSAGE,
                title = displayTitle,
                body = safeBody,
                badgeLabel = if (isGroup) "GROUP" else "NEW",
                avatarUrl = senderPhotoUrl.trim(),
                chatId = chatId,
                timestampMs = safeTs
            )
            )
            return
        }

        if (!canPostNotifications(ctx)) {
            val reason = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                "Blocked: POST_NOTIFICATIONS permission denied"
            } else {
                "Blocked: app notifications disabled in system settings"
            }
            android.util.Log.w("AppNotificationMgr", reason)
            if (forceSystemAlert) {
                PushDiagnosticsStore.recordDoubleTickResult(ctx, reason)
            }
            return
        }
        if (!PermissionHelper.isNotificationChannelEnabled(ctx, CHANNEL_CHAT_MESSAGES)) {
            val reason = "Blocked: Chat Messages notification channel is muted/disabled"
            android.util.Log.w("AppNotificationMgr", reason)
            if (forceSystemAlert) {
                PushDiagnosticsStore.recordDoubleTickResult(ctx, reason)
            }
            return
        }

        appendMessageToBuffer(
            ctx = ctx,
            chatId = chatId,
            displayTitle = displayTitle,
            isGroup = isGroup,
            safeGroup = safeGroup,
            senderPhotoUrl = senderPhotoUrl.trim(),
            msg = CachedThreadMessage(
                senderKey = senderUid.ifBlank { safeSender },
                senderName = safeSender,
                text = safeBody,
                timestampMs = safeTs,
                isSelf = false
            )
        )

        kotlinx.coroutines.runBlocking {
            postRichChatNotification(ctx = ctx, chatId = chatId, onlyAlertOnce = false, fastAvatarTimeoutMs = 450L)
        }
    }

    /** Posts a release alert whose tap opens Morgan so its Firestore gate can present the update. */
    fun showAppUpdateNotification(context: Context, versionName: String = "") {
        val ctx = context.applicationContext
        appContext = ctx
        ensureChannels(ctx)
        if (!canPostNotifications(ctx)) return
        val version = versionName.trim()
        val title = if (version.isBlank()) "Morgan update available" else "Morgan v$version is out!"
        val intent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_APPROVED_UPDATE, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            ctx, 7801, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(ctx, CHANNEL_CHAT_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_morgan)
            .setContentTitle(title)
            .setContentText("Tap to download the latest update with new features & fixes.")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Tap to download the latest update with new features & fixes."))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()
        NotificationManagerCompat.from(ctx).notify(7801, notification)
    }

    fun showMessageNotification(
        chatId: String,
        senderName: String,
        previewText: String,
        senderUid: String = "",
        senderPhotoUrl: String = "",
        isGroup: Boolean = false,
        groupName: String = "",
        timestampMs: Long = System.currentTimeMillis()
    ) {
        val ctx = appContext ?: return
        ensureChannels(ctx)
        if (chatId.isBlank()) return
        if (ActiveChatTracker.isViewingChatInForeground(chatId) ||
            AppLifecycleTracker.isViewingChatInForeground(chatId)
        ) return

        val safeSender = senderName.trim().ifBlank { "New Message" }
        val safeGroup = groupName.trim()
        val displayTitle = if (isGroup && safeGroup.isNotBlank() && !safeSender.contains(safeGroup)) {
            "$safeSender · $safeGroup"
        } else {
            safeSender
        }
        val safeBody = previewText.trim().ifBlank { "Sent a message" }
        val safeTs = if (timestampMs > 0L) timestampMs else System.currentTimeMillis()

        // While the user is actively using Morgan on another screen/tab, surface the
        // Obsidian-Glass floating heads-up banner with instant crisp audio/haptic.
        if (isEffectivelyInForeground()) {
            val bannerId = "msg_${chatId}_$safeTs"
            FeedbackManager.playMessageReceived(serverMessageId = bannerId, conversationId = chatId)
            enqueueInAppBanner(
                InAppNotificationBanner(
                id = bannerId,
                kind = InAppBannerKind.CHAT_MESSAGE,
                title = displayTitle,
                body = safeBody,
                badgeLabel = if (isGroup) "GROUP" else "NEW",
                avatarUrl = senderPhotoUrl.trim(),
                chatId = chatId,
                timestampMs = safeTs
            )
            )
            return
        }

        if (!canPostNotifications(ctx)) return

        appendMessageToBuffer(
            ctx = ctx,
            chatId = chatId,
            displayTitle = displayTitle,
            isGroup = isGroup,
            safeGroup = safeGroup,
            senderPhotoUrl = senderPhotoUrl.trim(),
            msg = CachedThreadMessage(
                senderKey = senderUid.ifBlank { safeSender },
                senderName = safeSender,
                text = safeBody,
                timestampMs = safeTs,
                isSelf = false
            )
        )

        notifScope.launch {
            postRichChatNotification(ctx = ctx, chatId = chatId, onlyAlertOnce = false, fastAvatarTimeoutMs = 850L)
        }
    }

    private fun appendMessageToBuffer(
        ctx: Context,
        chatId: String,
        displayTitle: String,
        isGroup: Boolean,
        safeGroup: String,
        senderPhotoUrl: String,
        msg: CachedThreadMessage
    ) {
        val threadList = chatHistory.computeIfAbsent(chatId) { loadPersistedUnreadMessages(ctx, chatId) }
        synchronized(threadList) {
            val isDuplicate = threadList.lastOrNull()?.let { last ->
                last.text == msg.text &&
                    last.senderKey == msg.senderKey &&
                    kotlin.math.abs(last.timestampMs - msg.timestampMs) < 3_000L
            } == true
            if (!isDuplicate) {
                threadList.add(msg)
                while (threadList.size > MAX_STACKED_MESSAGES) {
                    threadList.removeAt(0)
                }
            }
            persistUnreadMessages(ctx, chatId, threadList)
        }
        chatMeta[chatId] = CachedThreadMeta(
            title = displayTitle,
            isGroup = isGroup,
            groupName = safeGroup,
            senderPhotoUrl = senderPhotoUrl
        )
        activeChatNotifIds.add(chatId)
    }

    /**
     * Called by NotificationActionReceiver after an inline Quick Reply succeeds so the notification
     * shade shows "You: <reply>" cleanly without firing a second alert sound.
     */
    suspend fun appendOwnReplyToNotificationSuspend(chatId: String, replyText: String) {
        val ctx = appContext ?: return
        if (chatId.isBlank() || replyText.isBlank()) return
        ensureChannels(ctx)
        val threadList = chatHistory.computeIfAbsent(chatId) { loadPersistedUnreadMessages(ctx, chatId) }
        synchronized(threadList) {
            threadList.add(
                CachedThreadMessage(
                    senderKey = "self",
                    senderName = "You",
                    text = replyText.trim(),
                    timestampMs = System.currentTimeMillis(),
                    isSelf = true
                )
            )
            while (threadList.size > MAX_STACKED_MESSAGES) {
                threadList.removeAt(0)
            }
            persistUnreadMessages(ctx, chatId, threadList)
        }
        if (chatMeta[chatId] == null) {
            chatMeta[chatId] = CachedThreadMeta(
                title = "Morgan",
                isGroup = false,
                groupName = "",
                senderPhotoUrl = ""
            )
        }
        postRichChatNotification(ctx = ctx, chatId = chatId, onlyAlertOnce = true, fastAvatarTimeoutMs = 450L)
    }

    fun appendOwnReplyToNotification(chatId: String, replyText: String) {
        notifScope.launch {
            appendOwnReplyToNotificationSuspend(chatId, replyText)
        }
    }

    private suspend fun postRichChatNotification(
        ctx: Context,
        chatId: String,
        onlyAlertOnce: Boolean,
        fastAvatarTimeoutMs: Long = 850L
    ) {
        if (!canPostNotifications(ctx)) return
        ensureChannels(ctx)
        val meta = chatMeta[chatId] ?: return
        val messagesSnapshot = chatHistory[chatId]?.let { list ->
            synchronized(list) { list.toList() }
        }.orEmpty()
        if (messagesSnapshot.isEmpty()) return

        val latest = messagesSnapshot.last()
        val avatarBitmap = loadCircularAvatarOrMonogram(
            ctx = ctx,
            photoUrl = meta.senderPhotoUrl,
            displayName = latest.senderName.takeUnless { latest.isSelf } ?: meta.title,
            timeoutMs = fastAvatarTimeoutMs
        )

        val openIntent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_CHAT_ID, chatId)
        }
        val notificationId = chatId.hashCode()
        val openPendingIntent = PendingIntent.getActivity(
            ctx,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val selfPerson = Person.Builder()
            .setKey("morgan_self")
            .setName("You")
            .build()

        val messagingStyle = NotificationCompat.MessagingStyle(selfPerson).also { style ->
            style.setGroupConversation(meta.isGroup)
            if (meta.isGroup && meta.groupName.isNotBlank()) {
                style.setConversationTitle(meta.groupName)
            }
            messagesSnapshot.forEach { msg ->
                val person = if (msg.isSelf) {
                    selfPerson
                } else {
                    Person.Builder()
                        .setKey(msg.senderKey)
                        .setName(msg.senderName)
                        .setIcon(IconCompat.createWithBitmap(avatarBitmap))
                        .build()
                }
                style.addMessage(msg.text, msg.timestampMs, person)
            }
        }

        // Inline Quick Reply action (RemoteInput requires FLAG_MUTABLE on API 31+ with explicit receiver intent)
        val remoteInput = RemoteInput.Builder(NotificationActionReceiver.KEY_INLINE_REPLY_TEXT)
            .setLabel(ctx.getString(R.string.notif_action_reply_hint))
            .build()
        val replyIntent = Intent(ctx, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_INLINE_REPLY
            putExtra(EXTRA_OPEN_CHAT_ID, chatId)
        }
        val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val replyPendingIntent = PendingIntent.getBroadcast(
            ctx,
            notificationId xor 0x20000,
            replyIntent,
            replyFlags
        )
        val replyAction = NotificationCompat.Action.Builder(
            R.drawable.ic_notif_reply,
            ctx.getString(R.string.notif_action_reply),
            replyPendingIntent
        )
            .addRemoteInput(remoteInput)
            .setShowsUserInterface(false)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .build()

        // Mark as Read action
        val markReadIntent = Intent(ctx, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_MARK_READ
            putExtra(EXTRA_OPEN_CHAT_ID, chatId)
        }
        val markReadPendingIntent = PendingIntent.getBroadcast(
            ctx,
            notificationId xor 0x30000,
            markReadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val markReadAction = NotificationCompat.Action.Builder(
            R.drawable.ic_notif_done_all,
            ctx.getString(R.string.notif_action_mark_read),
            markReadPendingIntent
        )
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
            .setShowsUserInterface(false)
            .build()

        // Lockscreen-safe public version
        val publicNotification = NotificationCompat.Builder(ctx, CHANNEL_CHAT_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_morgan)
            .setColor(MORGAN_TERRACOTTA_COLOR)
            .setContentTitle("Morgan")
            .setContentText("New message received")
            .build()

        val notification = NotificationCompat.Builder(ctx, CHANNEL_CHAT_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_morgan)
            .setColor(MORGAN_TERRACOTTA_COLOR)
            .setLargeIcon(avatarBitmap)
            .setContentTitle(meta.title)
            .setContentText(latest.text)
            .setStyle(messagingStyle)
            .setWhen(latest.timestampMs)
            .setShowWhen(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPublicVersion(publicNotification)
            .setGroup(GROUP_KEY_MORGAN_CHAT)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setOnlyAlertOnce(onlyAlertOnce)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .addAction(replyAction)
            .addAction(markReadAction)
            .build()

        runCatching {
            val nm = NotificationManagerCompat.from(ctx)
            nm.notify(notificationId, notification)

            // Post clean bundled group summary when 2+ conversations have unread notifications
            if (activeChatNotifIds.size >= 2) {
                val summaryIntent = Intent(ctx, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val summaryPendingIntent = PendingIntent.getActivity(
                    ctx,
                    SUMMARY_CHAT_NOTIFICATION_ID,
                    summaryIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val summary = NotificationCompat.Builder(ctx, CHANNEL_CHAT_MESSAGES)
                    .setSmallIcon(R.drawable.ic_stat_morgan)
                    .setColor(MORGAN_TERRACOTTA_COLOR)
                    .setContentTitle("Morgan")
                    .setContentText("${activeChatNotifIds.size} active conversations")
                    .setStyle(
                        NotificationCompat.InboxStyle()
                            .setSummaryText("${activeChatNotifIds.size} unread chats")
                    )
                    .setGroup(GROUP_KEY_MORGAN_CHAT)
                    .setGroupSummary(true)
                    .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                    .setAutoCancel(true)
                    .setContentIntent(summaryPendingIntent)
                    .build()
                nm.notify(SUMMARY_CHAT_NOTIFICATION_ID, summary)
            }
        }.onFailure { err ->
            android.util.Log.e("AppNotificationMgr", "Rich notification notify failed: ${err.message}", err)
            PushDiagnosticsStore.recordDoubleTickResult(ctx, "Notify fallback: ${err.javaClass.simpleName}")
            runCatching {
                val fallback = NotificationCompat.Builder(ctx, CHANNEL_CHAT_MESSAGES)
                    .setSmallIcon(R.drawable.ic_stat_morgan)
                    .setColor(MORGAN_TERRACOTTA_COLOR)
                    .setContentTitle(meta.title)
                    .setContentText(latest.text)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setDefaults(NotificationCompat.DEFAULT_ALL)
                    .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                    .setAutoCancel(true)
                    .setContentIntent(openPendingIntent)
                    .build()
                NotificationManagerCompat.from(ctx).notify(notificationId, fallback)
            }
        }
    }

    fun showLudoRoomNotification(
        roomCode: String,
        title: String,
        body: String,
        modeLabel: String = "Classic Mode",
        isJoinAlert: Boolean = false
    ) {
        val ctx = appContext ?: return
        val normalizedCode = roomCode.trim().uppercase()
        if (normalizedCode.isBlank()) return
        if (isAppInForeground && currentlyOpenLudoRoomCode == normalizedCode) return

        val safeTitle = title.trim().ifBlank { "Ludo Room $normalizedCode" }
        val safeBody = body.trim().ifBlank { "Tap to jump into room $normalizedCode" }
        val pillLabel = if (isJoinAlert) "PLAYER READY" else "LIVE LUDO"

        if (isAppInForeground) {
            FeedbackManager.playMessageReceived(
                serverMessageId = "ludo_$normalizedCode",
                conversationId = normalizedCode
            )
            enqueueInAppBanner(
                InAppNotificationBanner(
                id = "ludo_${normalizedCode}_${System.currentTimeMillis()}",
                kind = InAppBannerKind.LUDO_INVITE,
                title = safeTitle,
                body = safeBody,
                badgeLabel = "#$normalizedCode",
                roomCode = normalizedCode,
                timestampMs = System.currentTimeMillis()
            )
            )
            return
        }

        if (!canPostNotifications(ctx)) return

        val openIntent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_LUDO_ROOM, normalizedCode)
        }
        val notificationId = 50_000 + (normalizedCode.hashCode() and 0x7FFF)
        val openPendingIntent = PendingIntent.getActivity(
            ctx,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(ctx, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_DISMISS_LUDO
            putExtra(EXTRA_OPEN_LUDO_ROOM, normalizedCode)
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            ctx,
            notificationId + 10_000,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val ludoBadge = drawLudoEmblemBitmap()

        val collapsedViews = RemoteViews(ctx.packageName, R.layout.notification_ludo_collapsed).apply {
            setImageViewBitmap(R.id.notif_ludo_badge, ludoBadge)
            setTextViewText(R.id.notif_ludo_title, safeTitle)
            setTextViewText(R.id.notif_ludo_body, safeBody)
            setTextViewText(R.id.notif_ludo_code_pill, "#$normalizedCode")
        }

        val expandedViews = RemoteViews(ctx.packageName, R.layout.notification_ludo_expanded).apply {
            setImageViewBitmap(R.id.notif_ludo_badge, ludoBadge)
            setTextViewText(R.id.notif_ludo_live_pill, pillLabel)
            setTextViewText(R.id.notif_ludo_mode_label, modeLabel.ifBlank { "Classic Mode" })
            setTextViewText(R.id.notif_ludo_code_pill, "#$normalizedCode")
            setTextViewText(R.id.notif_ludo_title, safeTitle)
            setTextViewText(R.id.notif_ludo_body, safeBody)
        }

        val notification = NotificationCompat.Builder(ctx, CHANNEL_LUDO_REQUESTS)
            .setSmallIcon(R.drawable.ic_stat_ludo)
            .setColor(MORGAN_LUDO_GOLD_COLOR)
            .setContentTitle(safeTitle)
            .setContentText(safeBody)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(collapsedViews)
            .setCustomBigContentView(expandedViews)
            .setCustomHeadsUpContentView(collapsedViews)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .addAction(
                R.drawable.ic_notif_play,
                ctx.getString(R.string.notif_action_join_ludo),
                openPendingIntent
            )
            .addAction(
                0,
                ctx.getString(R.string.notif_action_dismiss),
                dismissPendingIntent
            )
            .build()

        runCatching {
            NotificationManagerCompat.from(ctx).notify(notificationId, notification)
        }
    }

    fun cancelChatNotification(chatId: String) {
        val ctx = appContext ?: return
        chatHistory.remove(chatId)
        chatMeta.remove(chatId)
        activeChatNotifIds.remove(chatId)
        clearPersistedUnreadMessages(ctx, chatId)
        val notificationId = chatId.hashCode()
        val legacyNotificationId = 10_000 + (chatId.hashCode() and 0x7FFF)
        runCatching {
            val nm = NotificationManagerCompat.from(ctx)
            nm.cancel(notificationId)
            if (legacyNotificationId != notificationId) {
                nm.cancel(legacyNotificationId)
            }
            if (activeChatNotifIds.size <= 1) {
                nm.cancel(SUMMARY_CHAT_NOTIFICATION_ID)
            }
        }
    }

    fun showSnakesRoomNotification(
        roomCode: String,
        title: String,
        body: String
    ) {
        val ctx = appContext ?: return
        val normalizedCode = roomCode.trim().uppercase()
        if (normalizedCode.isBlank()) return
        if (isAppInForeground && currentlyOpenSnakesRoomCode == normalizedCode) return

        val safeTitle = title.trim().ifBlank { "🐍 Snakes & Ladders Invite" }
        val safeBody = body.trim().ifBlank { "Tap to join Snakes & Ladders room #$normalizedCode" }

        if (isAppInForeground) {
            FeedbackManager.playMessageReceived(
                serverMessageId = "snakes_$normalizedCode",
                conversationId = normalizedCode
            )
            enqueueInAppBanner(
                InAppNotificationBanner(
                id = "snakes_${normalizedCode}_${System.currentTimeMillis()}",
                kind = InAppBannerKind.SNAKES_INVITE,
                title = safeTitle,
                body = safeBody,
                badgeLabel = "#$normalizedCode",
                roomCode = normalizedCode,
                timestampMs = System.currentTimeMillis()
            )
            )
            return
        }

        if (!canPostNotifications(ctx)) return

        val openIntent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_SNAKES_ROOM, normalizedCode)
        }
        val notificationId = 60_000 + (normalizedCode.hashCode() and 0x7FFF)
        val openPendingIntent = PendingIntent.getActivity(
            ctx,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(ctx, CHANNEL_LUDO_REQUESTS)
            .setSmallIcon(R.drawable.ic_stat_ludo)
            .setColor(0xFF1F9D6B.toInt())
            .setContentTitle(safeTitle)
            .setContentText(safeBody)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .addAction(
                R.drawable.ic_notif_play,
                "Join Match",
                openPendingIntent
            )
            .build()

        runCatching {
            NotificationManagerCompat.from(ctx).notify(notificationId, notification)
        }
    }

    fun showChessRoomNotification(
        roomCode: String,
        title: String,
        body: String
    ) {
        val ctx = appContext ?: return
        val normalizedCode = roomCode.trim().uppercase()
        if (normalizedCode.isBlank()) return
        if (isAppInForeground && currentlyOpenChessRoomCode == normalizedCode) return

        val safeTitle = title.trim().ifBlank { "♟️ Chess Invite" }
        val safeBody = body.trim().ifBlank { "Tap to join Chess room #$normalizedCode" }

        if (isAppInForeground) {
            FeedbackManager.playMessageReceived(
                serverMessageId = "chess_$normalizedCode",
                conversationId = normalizedCode
            )
            enqueueInAppBanner(
                InAppNotificationBanner(
                id = "chess_${normalizedCode}_${System.currentTimeMillis()}",
                kind = InAppBannerKind.CHESS_INVITE,
                title = safeTitle,
                body = safeBody,
                badgeLabel = "#$normalizedCode",
                roomCode = normalizedCode,
                timestampMs = System.currentTimeMillis()
            )
            )
            return
        }

        if (!canPostNotifications(ctx)) return

        val openIntent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_CHESS_ROOM, normalizedCode)
        }
        val notificationId = 70_000 + (normalizedCode.hashCode() and 0x7FFF)
        val openPendingIntent = PendingIntent.getActivity(
            ctx,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(ctx, CHANNEL_LUDO_REQUESTS)
            .setSmallIcon(R.drawable.ic_stat_ludo)
            .setColor(0xFFD99B38.toInt())
            .setContentTitle(safeTitle)
            .setContentText(safeBody)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .addAction(
                R.drawable.ic_notif_play,
                "Join Chess",
                openPendingIntent
            )
            .build()

        runCatching {
            NotificationManagerCompat.from(ctx).notify(notificationId, notification)
        }
    }

    fun showDotsRoomNotification(
        roomCode: String,
        title: String,
        body: String
    ) {
        val ctx = appContext ?: return
        val normalizedCode = roomCode.trim().uppercase()
        if (normalizedCode.isBlank()) return
        if (isAppInForeground && currentlyOpenDotsRoomCode == normalizedCode) return

        val safeTitle = title.trim().ifBlank { "✏️ Dots & Boxes Invite" }
        val safeBody = body.trim().ifBlank { "Tap to join Dots & Boxes room #$normalizedCode" }

        if (isAppInForeground) {
            FeedbackManager.playMessageReceived(
                serverMessageId = "dots_$normalizedCode",
                conversationId = normalizedCode
            )
            enqueueInAppBanner(
                InAppNotificationBanner(
                id = "dots_${normalizedCode}_${System.currentTimeMillis()}",
                kind = InAppBannerKind.DOTS_INVITE,
                title = safeTitle,
                body = safeBody,
                badgeLabel = "#$normalizedCode",
                roomCode = normalizedCode,
                timestampMs = System.currentTimeMillis()
            )
            )
            return
        }

        if (!canPostNotifications(ctx)) return

        val openIntent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_DOTS_ROOM, normalizedCode)
        }
        val notificationId = 80_000 + (normalizedCode.hashCode() and 0x7FFF)
        val openPendingIntent = PendingIntent.getActivity(
            ctx,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(ctx, CHANNEL_LUDO_REQUESTS)
            .setSmallIcon(R.drawable.ic_stat_ludo)
            .setColor(0xFFE06B58.toInt())
            .setContentTitle(safeTitle)
            .setContentText(safeBody)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .addAction(
                R.drawable.ic_notif_play,
                "Join Dots",
                openPendingIntent
            )
            .build()

        runCatching {
            NotificationManagerCompat.from(ctx).notify(notificationId, notification)
        }
    }

    fun cancelLudoNotification(roomCode: String) {
        val ctx = appContext ?: return
        val normalizedCode = roomCode.trim().uppercase()
        val notificationId = 50_000 + (normalizedCode.hashCode() and 0x7FFF)
        runCatching { NotificationManagerCompat.from(ctx).cancel(notificationId) }
    }

    fun cancelSnakesNotification(roomCode: String) {
        val ctx = appContext ?: return
        val normalizedCode = roomCode.trim().uppercase()
        val notificationId = 60_000 + (normalizedCode.hashCode() and 0x7FFF)
        runCatching { NotificationManagerCompat.from(ctx).cancel(notificationId) }
    }

    fun cancelChessNotification(roomCode: String) {
        val ctx = appContext ?: return
        val normalizedCode = roomCode.trim().uppercase()
        val notificationId = 70_000 + (normalizedCode.hashCode() and 0x7FFF)
        runCatching { NotificationManagerCompat.from(ctx).cancel(notificationId) }
    }

    fun cancelDotsNotification(roomCode: String) {
        val ctx = appContext ?: return
        val normalizedCode = roomCode.trim().uppercase()
        val notificationId = 80_000 + (normalizedCode.hashCode() and 0x7FFF)
        runCatching { NotificationManagerCompat.from(ctx).cancel(notificationId) }
    }

    fun showStrikePitchRoomNotification(
        roomCode: String,
        title: String,
        body: String
    ) {
        val ctx = appContext ?: return
        val normalizedCode = roomCode.trim().uppercase()
        if (normalizedCode.isBlank()) return
        if (isAppInForeground && currentlyOpenStrikeRoomCode == normalizedCode) return

        val safeTitle = title.trim().ifBlank { "⚽ Strike Pitch Invite" }
        val safeBody = body.trim().ifBlank { "Tap to join Strike Pitch room #$normalizedCode" }

        if (isAppInForeground) {
            FeedbackManager.playMessageReceived(
                serverMessageId = "strike_$normalizedCode",
                conversationId = normalizedCode
            )
            enqueueInAppBanner(
                InAppNotificationBanner(
                id = "strike_${normalizedCode}_${System.currentTimeMillis()}",
                kind = InAppBannerKind.STRIKE_INVITE,
                title = safeTitle,
                body = safeBody,
                badgeLabel = "#$normalizedCode",
                roomCode = normalizedCode,
                timestampMs = System.currentTimeMillis()
            )
            )
            return
        }

        if (!canPostNotifications(ctx)) return

        val openIntent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_STRIKE_ROOM, normalizedCode)
        }
        val notificationId = 90_000 + (normalizedCode.hashCode() and 0x7FFF)
        val openPendingIntent = PendingIntent.getActivity(
            ctx,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(ctx, CHANNEL_LUDO_REQUESTS)
            .setSmallIcon(R.drawable.ic_stat_ludo)
            .setColor(0xFF4ADE80.toInt())
            .setContentTitle(safeTitle)
            .setContentText(safeBody)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .addAction(
                R.drawable.ic_notif_play,
                "Join Match",
                openPendingIntent
            )
            .build()

        runCatching {
            NotificationManagerCompat.from(ctx).notify(notificationId, notification)
        }
    }

    fun cancelStrikePitchNotification(roomCode: String) {
        val ctx = appContext ?: return
        val normalizedCode = roomCode.trim().uppercase()
        val notificationId = 90_000 + (normalizedCode.hashCode() and 0x7FFF)
        runCatching { NotificationManagerCompat.from(ctx).cancel(notificationId) }
    }

    fun showTicTacToeRoomNotification(
        roomCode: String,
        title: String,
        body: String
    ) {
        val ctx = appContext ?: return
        val normalizedCode = roomCode.trim().uppercase()
        if (normalizedCode.isBlank()) return
        if (isAppInForeground && currentlyOpenTicTacToeRoomCode == normalizedCode) return

        val safeTitle = title.trim().ifBlank { "✕○ Tic Tac Toe Invite" }
        val safeBody = body.trim().ifBlank { "Tap to join Tic Tac Toe room #$normalizedCode" }

        if (isAppInForeground) {
            FeedbackManager.playMessageReceived(
                serverMessageId = "ttt_$normalizedCode",
                conversationId = normalizedCode
            )
            enqueueInAppBanner(
                InAppNotificationBanner(
                id = "ttt_${normalizedCode}_${System.currentTimeMillis()}",
                kind = InAppBannerKind.TICTACTOE_INVITE,
                title = safeTitle,
                body = safeBody,
                badgeLabel = "#$normalizedCode",
                roomCode = normalizedCode,
                timestampMs = System.currentTimeMillis()
            )
            )
            return
        }

        if (!canPostNotifications(ctx)) return

        val openIntent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TICTACTOE_ROOM, normalizedCode)
        }
        val notificationId = 95_000 + (normalizedCode.hashCode() and 0x7FFF)
        val openPendingIntent = PendingIntent.getActivity(
            ctx,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(ctx, CHANNEL_LUDO_REQUESTS)
            .setSmallIcon(R.drawable.ic_stat_ludo)
            .setColor(0xFFD71921.toInt())
            .setContentTitle(safeTitle)
            .setContentText(safeBody)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .addAction(
                R.drawable.ic_notif_play,
                "Join Match",
                openPendingIntent
            )
            .build()

        runCatching {
            NotificationManagerCompat.from(ctx).notify(notificationId, notification)
        }
    }

    fun cancelTicTacToeNotification(roomCode: String) {
        val ctx = appContext ?: return
        val normalizedCode = roomCode.trim().uppercase()
        val notificationId = 95_000 + (normalizedCode.hashCode() and 0x7FFF)
        runCatching { NotificationManagerCompat.from(ctx).cancel(notificationId) }
    }

    fun showIncomingCallNotification(
        context: Context,
        callId: String,
        chatId: String,
        callerName: String,
        body: String,
        callerUid: String,
        callerPhotoUrl: String = "",
        isVideo: Boolean = false
    ) {
        val ctx = context.applicationContext
        init(ctx)
        if (!canPostNotifications(ctx)) return
        val notifId = 94_000 + (callId.hashCode() and 0x7FFF)
        val openIntent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_OPEN_CALL_ID, callId)
            putExtra(EXTRA_OPEN_CALL_CHAT_ID, chatId)
        }
        val openPending = PendingIntent.getActivity(
            ctx,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(ctx, CHANNEL_INCOMING_CALLS)
            .setSmallIcon(R.drawable.ic_stat_morgan)
            .setColor(0xFF10B981.toInt())
            .setContentTitle(callerName.ifBlank { if (isVideo) "Incoming video call" else "Incoming voice call" })
            .setContentText(body.ifBlank { "Tap to answer" })
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setTimeoutAfter(35_000L)
            .setContentIntent(openPending)
            .setFullScreenIntent(openPending, true)
            .build()
        runCatching {
            NotificationManagerCompat.from(ctx).notify(notifId, notification)
        }
    }

    fun cancelIncomingCallNotification(callId: String) {
        val ctx = appContext ?: return
        val notifId = 94_000 + (callId.hashCode() and 0x7FFF)
        runCatching { NotificationManagerCompat.from(ctx).cancel(notifId) }
    }

    fun cancelAll() {
        val ctx = appContext ?: return
        chatHistory.clear()
        chatMeta.clear()
        activeChatNotifIds.clear()
        runCatching {
            ctx.getSharedPreferences(UNREAD_NOTIF_PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        }
        clearAllInAppBanners()
        runCatching { NotificationManagerCompat.from(ctx).cancelAll() }
    }

    // -------------------------------------------------------------------------
    // Custom Avatar & Ludo Emblem Bitmap Generators
    // -------------------------------------------------------------------------

    private suspend fun loadCircularAvatarOrMonogram(
        ctx: Context,
        photoUrl: String,
        displayName: String,
        timeoutMs: Long = 850L
    ): Bitmap {
        val cleanUrl = photoUrl.trim()
        if (cleanUrl.startsWith("http://", ignoreCase = true) ||
            cleanUrl.startsWith("https://", ignoreCase = true)
        ) {
            val fetched = withTimeoutOrNull(timeoutMs) {
                runCatching {
                    val request = ImageRequest.Builder(ctx)
                        .data(cleanUrl)
                        .size(128, 128)
                        .allowHardware(false)
                        .transformations(CircleCropTransformation())
                        .build()
                    val result = Coil.imageLoader(ctx).execute(request)
                    (result as? SuccessResult)?.drawable?.let { drawable ->
                        (drawable as? BitmapDrawable)?.bitmap
                    }
                }.getOrNull()
            }
            if (fetched != null && !fetched.isRecycled) {
                return fetched
            }
        }
        return drawMonogramAvatarBitmap(displayName)
    }

    private fun drawMonogramAvatarBitmap(displayName: String): Bitmap {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f
        val radius = size / 2f

        val palettes = arrayOf(
            intArrayOf(0xFFE86A33.toInt(), 0xFFD9461F.toInt()),
            intArrayOf(0xFFF59E0B.toInt(), 0xFFD97706.toInt()),
            intArrayOf(0xFF14B8A6.toInt(), 0xFF0F766E.toInt()),
            intArrayOf(0xFF6366F1.toInt(), 0xFF4338CA.toInt()),
            intArrayOf(0xFFEC4899.toInt(), 0xFFBE185D.toInt())
        )
        val colors = palettes[(displayName.hashCode() and 0x7FFFFFFF) % palettes.size]
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), colors[0], colors[1], Shader.TileMode.CLAMP)
        }
        canvas.drawCircle(cx, cy, radius, bgPaint)

        // Subtle luminous inner ring
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.argb(90, 255, 255, 255)
        }
        canvas.drawCircle(cx, cy, radius - 3.5f, ringPaint)

        val parts = displayName.trim().split(" ").filter { it.isNotBlank() }
        val initials = when {
            parts.size >= 2 -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
            parts.isNotEmpty() -> parts[0].take(2).uppercase()
            else -> "M"
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = if (initials.length == 1) 54f else 46f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(initials, cx, textY, textPaint)
        return bmp
    }

    private fun drawLudoEmblemBitmap(): Bitmap {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f
        val radius = size / 2f

        // Obsidian metallic circle backdrop
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, size.toFloat(), size.toFloat(),
                0xFF2B1F16.toInt(), 0xFF14110F.toInt(), Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, radius, bgPaint)

        // Four subtle Ludo quadrant corner arcs
        val qRect = RectF(14f, 14f, size - 14f, size - 14f)
        val qPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 8f
            strokeCap = Paint.Cap.ROUND
        }
        val quadColors = intArrayOf(
            0xFFEF4444.toInt(),
            0xFF22C55E.toInt(),
            0xFFFACC15.toInt(),
            0xFF3B82F6.toInt()
        )
        quadColors.forEachIndexed { i, c ->
            qPaint.color = c
            canvas.drawArc(qRect, i * 90f + 12f, 66f, false, qPaint)
        }

        // Crisp ivory-gold center die with 5 pips
        val dieRect = RectF(36f, 36f, size - 36f, size - 36f)
        val diePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                dieRect.left, dieRect.top, dieRect.right, dieRect.bottom,
                0xFFFFFBF2.toInt(), 0xFFF3DEC0.toInt(), Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(dieRect, 14f, 14f, diePaint)

        val pipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1E1611.toInt()
        }
        val pipR = 5.4f
        val pips = arrayOf(
            49f to 49f,
            79f to 49f,
            64f to 64f,
            49f to 79f,
            79f to 79f
        )
        pips.forEach { (px, py) ->
            canvas.drawCircle(px, py, pipR, pipPaint)
        }
        return bmp
    }
}
