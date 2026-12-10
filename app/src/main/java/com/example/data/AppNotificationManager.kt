package com.example.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Centralized Android notification manager for Morgan live Chat messages and Ludo Room alerts.
 * Registers two high-importance channels (`morgan_chat_messages`, `morgan_ludo_requests`) and
 * suppresses alerts when the user is already actively viewing that exact Chat or Ludo Room.
 */
object AppNotificationManager {
    const val CHANNEL_CHAT_MESSAGES = "morgan_chat_messages"
    const val CHANNEL_LUDO_REQUESTS = "morgan_ludo_requests"

    const val EXTRA_OPEN_CHAT_ID = "open_chat_id"
    const val EXTRA_OPEN_LUDO_ROOM = "open_ludo_room"

    @Volatile
    private var appContext: Context? = null

    @Volatile
    var currentlyOpenChatId: String? = null
        private set

    @Volatile
    var currentlyOpenLudoRoomCode: String? = null
        private set

    @Volatile
    var isAppInForeground: Boolean = false
        private set

    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val chatChannel = NotificationChannel(
                CHANNEL_CHAT_MESSAGES,
                "Chat Messages",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Real-time direct message and group chat alerts"
                enableVibration(true)
                enableLights(true)
            }
            val ludoChannel = NotificationChannel(
                CHANNEL_LUDO_REQUESTS,
                "Ludo Room Invites & Players",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Ludo room invites and match player-joined alerts"
                enableVibration(true)
                enableLights(true)
            }
            manager.createNotificationChannel(chatChannel)
            manager.createNotificationChannel(ludoChannel)
        }
    }

    fun setAppInForeground(inForeground: Boolean) {
        isAppInForeground = inForeground
    }

    fun setCurrentlyOpenChat(chatId: String?) {
        currentlyOpenChatId = chatId?.takeIf { it.isNotBlank() }
        if (!currentlyOpenChatId.isNullOrBlank()) {
            cancelChatNotification(currentlyOpenChatId!!)
        }
    }

    fun setCurrentlyOpenLudoRoom(roomCode: String?) {
        currentlyOpenLudoRoomCode = roomCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        if (!currentlyOpenLudoRoomCode.isNullOrBlank()) {
            cancelLudoNotification(currentlyOpenLudoRoomCode!!)
        }
    }

    fun clearActiveScreenState() {
        currentlyOpenChatId = null
        currentlyOpenLudoRoomCode = null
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

    fun showMessageNotification(
        chatId: String,
        senderName: String,
        previewText: String
    ) {
        val ctx = appContext ?: return
        if (chatId.isBlank()) return
        if (isAppInForeground && currentlyOpenChatId == chatId) return
        if (!canPostNotifications(ctx)) return

        val intent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_CHAT_ID, chatId)
        }
        val notificationId = 10_000 + (chatId.hashCode() and 0x7FFF)
        val pendingIntent = PendingIntent.getActivity(
            ctx,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val safeTitle = senderName.trim().ifBlank { "New Message" }
        val safeBody = previewText.trim().ifBlank { "Sent a message" }

        val notification = NotificationCompat.Builder(ctx, CHANNEL_CHAT_MESSAGES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(safeTitle)
            .setContentText(safeBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(safeBody))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(ctx).notify(notificationId, notification)
        }
    }

    fun showLudoRoomNotification(
        roomCode: String,
        title: String,
        body: String
    ) {
        val ctx = appContext ?: return
        val normalizedCode = roomCode.trim().uppercase()
        if (normalizedCode.isBlank()) return
        if (isAppInForeground && currentlyOpenLudoRoomCode == normalizedCode) return
        if (!canPostNotifications(ctx)) return

        val intent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_LUDO_ROOM, normalizedCode)
        }
        val notificationId = 50_000 + (normalizedCode.hashCode() and 0x7FFF)
        val pendingIntent = PendingIntent.getActivity(
            ctx,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(ctx, CHANNEL_LUDO_REQUESTS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title.trim().ifBlank { "Ludo Room $normalizedCode" })
            .setContentText(body.trim().ifBlank { "Tap to jump into room $normalizedCode" })
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(ctx).notify(notificationId, notification)
        }
    }

    fun cancelChatNotification(chatId: String) {
        val ctx = appContext ?: return
        val notificationId = 10_000 + (chatId.hashCode() and 0x7FFF)
        runCatching { NotificationManagerCompat.from(ctx).cancel(notificationId) }
    }

    fun cancelLudoNotification(roomCode: String) {
        val ctx = appContext ?: return
        val normalizedCode = roomCode.trim().uppercase()
        val notificationId = 50_000 + (normalizedCode.hashCode() and 0x7FFF)
        runCatching { NotificationManagerCompat.from(ctx).cancel(notificationId) }
    }

    fun cancelAll() {
        val ctx = appContext ?: return
        runCatching { NotificationManagerCompat.from(ctx).cancelAll() }
    }
}
