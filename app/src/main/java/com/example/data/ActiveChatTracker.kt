package com.example.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONArray

/**
 * Lightweight, process-death-safe tracker for:
 * 1. Foreground app state (`isAppInForeground`) & currently open chat (`activeChatId`),
 *    with automatic cancellation of unread notifications the instant a chat opens.
 * 2. Seen-message ring buffer (last 100 message IDs) + per-chat `lastReadAtMs` and
 *    `lastAppForegroundAtMs` persisted in `SharedPreferences` so late/delayed FCM pushes
 *    for messages the user already viewed via Firestore are silently dropped.
 */
object ActiveChatTracker : DefaultLifecycleObserver {
    private const val PREFS_NAME = "morgan_active_seen_tracker_v1"
    private const val KEY_SEEN_IDS = "seen_message_ids_ring"
    private const val KEY_LAST_FOREGROUND_MS = "last_app_foreground_ms"
    private const val KEY_READ_PREFIX = "last_read_ms_"
    private const val KEY_OPENED_PREFIX = "last_opened_ms_"
    private const val MAX_SEEN_RING_SIZE = 100
    const val STALE_PUSH_THRESHOLD_MS = 3L * 60L * 1_000L

    @Volatile
    private var initialized: Boolean = false

    @Volatile
    private var hydratedFromDisk: Boolean = false

    @Volatile
    private var appContextRef: Context? = null

    @Volatile
    var isAppInForeground: Boolean = false
        private set

    @Volatile
    var activeChatId: String? = null
        private set

    @Volatile
    var lastAppForegroundAtMs: Long = 0L
        private set

    private val seenRingLock = Any()
    private val seenMessageIds = LinkedHashSet<String>(MAX_SEEN_RING_SIZE + 16)
    private val lastReadAtMsByChat = ConcurrentHashMap<String, Long>()
    private val lastOpenedAtMsByChat = ConcurrentHashMap<String, Long>()

    @Synchronized
    fun init(context: Context) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        ensureHydrated(appCtx)
        if (initialized) return
        initialized = true
        runCatching {
            ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        }
    }

    fun onAppForegrounded(context: Context) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        ensureHydrated(appCtx)
        isAppInForeground = true
        val now = System.currentTimeMillis()
        lastAppForegroundAtMs = now
        runCatching {
            prefs(appCtx).edit().putLong(KEY_LAST_FOREGROUND_MS, now).apply()
        }
    }

    fun onAppBackgrounded(context: Context? = appContextRef) {
        val appCtx = context?.applicationContext ?: appContextRef
        isAppInForeground = false
        activeChatId = null
        if (appCtx != null) {
            val now = System.currentTimeMillis()
            lastAppForegroundAtMs = maxOf(lastAppForegroundAtMs, now)
            runCatching {
                prefs(appCtx).edit().putLong(KEY_LAST_FOREGROUND_MS, lastAppForegroundAtMs).apply()
            }
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        isAppInForeground = true
        val now = System.currentTimeMillis()
        lastAppForegroundAtMs = now
        appContextRef?.let { ctx ->
            runCatching {
                prefs(ctx).edit().putLong(KEY_LAST_FOREGROUND_MS, now).apply()
            }
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        onAppBackgrounded(appContextRef)
    }

    /**
     * Marks [chatId] as the currently visible conversation (or `null` when leaving chat).
     * Automatically cancels any unread notification for [chatId] immediately.
     */
    fun setActiveChat(context: Context?, chatId: String?) {
        val appCtx = context?.applicationContext ?: appContextRef
        if (appCtx != null) {
            appContextRef = appCtx
            ensureHydrated(appCtx)
        }
        val clean = chatId?.trim()?.takeIf { it.isNotBlank() && !it.startsWith("__warm_") }
        activeChatId = clean
        if (clean != null && appCtx != null) {
            val now = System.currentTimeMillis()
            val prevOpen = lastOpenedAtMsByChat[clean] ?: 0L
            if (now > prevOpen) {
                lastOpenedAtMsByChat[clean] = now
                runCatching {
                    prefs(appCtx).edit().putLong(KEY_OPENED_PREFIX + clean, now).apply()
                }
            }
            cancelChatNotifications(appCtx, clean)
        }
    }

    fun clearActiveChatIfMatches(chatId: String?) {
        val clean = chatId?.trim().orEmpty()
        if (clean.isBlank() || activeChatId == clean) {
            activeChatId = null
        }
    }

    fun isViewingChatInForeground(chatId: String?): Boolean {
        val clean = chatId?.trim().orEmpty()
        return clean.isNotBlank() && isAppInForeground && activeChatId == clean
    }

    fun cancelChatNotifications(context: Context, chatId: String) {
        val clean = chatId.trim()
        if (clean.isBlank()) return
        val appCtx = context.applicationContext
        runCatching {
            val nm = NotificationManagerCompat.from(appCtx)
            nm.cancel(clean.hashCode())
            // Also cancel legacy shifted notification ID if present from an older build
            nm.cancel(10_000 + (clean.hashCode() and 0x7FFF))
        }
        AppNotificationManager.cancelChatNotification(clean)
    }

    /**
     * Records a single seen message ID into the 100-entry ring buffer and advances `lastReadAtMs[chatId]`.
     */
    fun markMessageSeen(
        chatId: String,
        messageId: String,
        messageTimestampMs: Long,
        context: Context? = appContextRef
    ) {
        val cleanChat = chatId.trim()
        val cleanMsg = messageId.trim()
        if (cleanChat.isBlank() && cleanMsg.isBlank()) return
        val appCtx = context?.applicationContext ?: appContextRef
        if (appCtx != null) {
            appContextRef = appCtx
            ensureHydrated(appCtx)
        }

        var ringChanged = false
        if (cleanMsg.isNotBlank()) {
            synchronized(seenRingLock) {
                if (addToRingLocked(cleanMsg)) ringChanged = true
                if (cleanChat.isNotBlank() && addToRingLocked("$cleanChat:$cleanMsg")) {
                    ringChanged = true
                }
            }
        }

        var readChanged = false
        val effectiveTs = if (messageTimestampMs > 0L) messageTimestampMs else System.currentTimeMillis()
        if (cleanChat.isNotBlank()) {
            val prev = lastReadAtMsByChat[cleanChat] ?: 0L
            if (effectiveTs > prev) {
                lastReadAtMsByChat[cleanChat] = effectiveTs
                readChanged = true
            }
        }

        if ((ringChanged || readChanged) && appCtx != null) {
            persistUpdates(appCtx, ringChanged, if (readChanged) cleanChat else null, effectiveTs)
        }
    }

    /**
     * Batch variant for recording visible Firestore messages inside an open conversation
     * with a single SharedPreferences commit.
     */
    fun markMessagesSeen(
        context: Context?,
        chatId: String,
        messages: List<Pair<String, Long>>
    ) {
        val cleanChat = chatId.trim()
        if (cleanChat.isBlank() || messages.isEmpty()) return
        val appCtx = context?.applicationContext ?: appContextRef
        if (appCtx != null) {
            appContextRef = appCtx
            ensureHydrated(appCtx)
        }

        var ringChanged = false
        var maxTs = lastReadAtMsByChat[cleanChat] ?: 0L
        synchronized(seenRingLock) {
            for ((rawId, ts) in messages) {
                val id = rawId.trim()
                if (id.isNotBlank()) {
                    if (addToRingLocked(id)) ringChanged = true
                    if (addToRingLocked("$cleanChat:$id")) ringChanged = true
                }
                if (ts > maxTs) {
                    maxTs = ts
                }
            }
        }

        val prevRead = lastReadAtMsByChat[cleanChat] ?: 0L
        val readChanged = maxTs > prevRead
        if (readChanged) {
            lastReadAtMsByChat[cleanChat] = maxTs
        }

        if ((ringChanged || readChanged) && appCtx != null) {
            persistUpdates(appCtx, ringChanged, if (readChanged) cleanChat else null, maxTs)
        }
    }

    fun markChatRead(
        context: Context?,
        chatId: String,
        readAtMs: Long = System.currentTimeMillis()
    ) {
        val cleanChat = chatId.trim()
        if (cleanChat.isBlank()) return
        val appCtx = context?.applicationContext ?: appContextRef
        if (appCtx != null) {
            appContextRef = appCtx
            ensureHydrated(appCtx)
        }
        val effectiveTs = if (readAtMs > 0L) readAtMs else System.currentTimeMillis()
        val prev = lastReadAtMsByChat[cleanChat] ?: 0L
        if (effectiveTs > prev) {
            lastReadAtMsByChat[cleanChat] = effectiveTs
            if (appCtx != null) {
                runCatching {
                    prefs(appCtx).edit().putLong(KEY_READ_PREFIX + cleanChat, effectiveTs).apply()
                }
            }
        }
        if (appCtx != null) {
            cancelChatNotifications(appCtx, cleanChat)
        }
    }

    /**
     * Returns `true` if the user ALREADY saw [messageId] (via Firestore or local read)
     * or already read [chatId] at or after [sentAtMs].
     */
    fun hasSeenMessage(
        context: Context,
        chatId: String,
        messageId: String,
        sentAtMs: Long
    ): Boolean {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        ensureHydrated(appCtx)

        val cleanChat = chatId.trim()
        val cleanMsg = messageId.trim()

        if (cleanMsg.isNotBlank()) {
            val inRing = synchronized(seenRingLock) {
                cleanMsg in seenMessageIds ||
                    (cleanChat.isNotBlank() && "$cleanChat:$cleanMsg" in seenMessageIds)
            }
            if (inRing) return true
        }

        if (cleanChat.isNotBlank() && sentAtMs > 0L) {
            val lastRead = lastReadAtMsByChat[cleanChat] ?: 0L
            // When messageId is present and NOT in the seen ring buffer, tolerate clock skew
            // between devices so a slightly ahead local clock never drops a brand-new notification.
            val skewBufferMs = if (cleanMsg.isNotBlank()) 60_000L else 5_000L
            if (lastRead > sentAtMs + skewBufferMs) return true
        }
        return false
    }

    /**
     * Drops stale delayed pushes (> 3 minutes old) when the user has already opened
     * the app or the chat since [sentAtMs].
     */
    fun isStaleAfterAppOrChatOpen(
        context: Context,
        chatId: String,
        sentAtMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (sentAtMs <= 0L) return false
        if (nowMs - sentAtMs <= STALE_PUSH_THRESHOLD_MS) return false

        val appCtx = context.applicationContext
        appContextRef = appCtx
        ensureHydrated(appCtx)

        val cleanChat = chatId.trim()
        val openedAppSince = lastAppForegroundAtMs >= sentAtMs
        val openedChatSince = cleanChat.isNotBlank() && (lastOpenedAtMsByChat[cleanChat] ?: 0L) >= sentAtMs
        val readChatSince = cleanChat.isNotBlank() && (lastReadAtMsByChat[cleanChat] ?: 0L) >= sentAtMs
        return openedAppSince || openedChatSince || readChatSince
    }

    fun clearOnSignOut(context: Context) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        activeChatId = null
        synchronized(seenRingLock) {
            seenMessageIds.clear()
        }
        lastReadAtMsByChat.clear()
        lastOpenedAtMsByChat.clear()
        lastAppForegroundAtMs = 0L
        hydratedFromDisk = true
        runCatching {
            prefs(appCtx).edit().clear().apply()
        }
    }

    private fun addToRingLocked(key: String): Boolean {
        if (key in seenMessageIds) return false
        seenMessageIds.add(key)
        while (seenMessageIds.size > MAX_SEEN_RING_SIZE * 2) {
            val first = seenMessageIds.firstOrNull() ?: break
            seenMessageIds.remove(first)
        }
        return true
    }

    private fun persistUpdates(
        appCtx: Context,
        persistRing: Boolean,
        readChatId: String?,
        readTs: Long
    ) {
        runCatching {
            val editor = prefs(appCtx).edit()
            if (persistRing) {
                val snapshot = synchronized(seenRingLock) { seenMessageIds.toList() }
                val arr = JSONArray()
                snapshot.takeLast(MAX_SEEN_RING_SIZE * 2).forEach { arr.put(it) }
                editor.putString(KEY_SEEN_IDS, arr.toString())
            }
            if (!readChatId.isNullOrBlank() && readTs > 0L) {
                editor.putLong(KEY_READ_PREFIX + readChatId, readTs)
            }
            editor.apply()
        }
    }

    private fun ensureHydrated(appCtx: Context) {
        if (hydratedFromDisk) return
        synchronized(this) {
            if (hydratedFromDisk) return
            runCatching {
                val sp = prefs(appCtx)
                lastAppForegroundAtMs = maxOf(
                    lastAppForegroundAtMs,
                    sp.getLong(KEY_LAST_FOREGROUND_MS, 0L)
                )
                val rawRing = sp.getString(KEY_SEEN_IDS, null).orEmpty()
                if (rawRing.isNotBlank()) {
                    val arr = JSONArray(rawRing)
                    synchronized(seenRingLock) {
                        for (i in 0 until arr.length()) {
                            val item = arr.optString(i).trim()
                            if (item.isNotBlank()) {
                                addToRingLocked(item)
                            }
                        }
                    }
                }
                sp.all.forEach { (key, value) ->
                    if (value is Long && value > 0L) {
                        when {
                            key.startsWith(KEY_READ_PREFIX) -> {
                                val cid = key.removePrefix(KEY_READ_PREFIX)
                                if (cid.isNotBlank()) {
                                    lastReadAtMsByChat.merge(cid, value) { a, b -> maxOf(a, b) }
                                }
                            }
                            key.startsWith(KEY_OPENED_PREFIX) -> {
                                val cid = key.removePrefix(KEY_OPENED_PREFIX)
                                if (cid.isNotBlank()) {
                                    lastOpenedAtMsByChat.merge(cid, value) { a, b -> maxOf(a, b) }
                                }
                            }
                        }
                    }
                }
            }
            hydratedFromDisk = true
        }
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
