package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import android.util.LruCache
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.ChatLockManager
import com.example.data.PermissionHelper
import com.example.ui.components.GlyphHighlightEmblem
import com.example.ui.components.GlyphSmartHighlight
import com.example.ui.components.GlyphSmartHighlightBridge
import java.util.Locale

/**
 * Persists the latest non-locked smart notification highlight into `SharedPreferences`
 * and mirrors it into [GlyphSmartHighlightBridge] so opening Morgan echoes the matching
 * dot-matrix emblem inside the 58.dp Glyph Matrix strip.
 *
 * Strictly never stores locked chat content.
 */
object SmartHighlightStore {
    private const val PREFS_NAME = "morgan_smart_highlights"
    private const val KEY_TITLE = "title"
    private const val KEY_BODY = "body"
    private const val KEY_SUBTEXT = "subtext"
    private const val KEY_BADGE_ICON = "badge_icon"
    private const val KEY_DEEP_LINK = "deep_link"
    private const val KEY_RECEIVED_AT_MS = "received_at_ms"
    private const val HIGHLIGHT_TTL_MS = 36L * 60L * 60L * 1000L

    fun saveHighlight(
        context: Context,
        title: String,
        body: String,
        subtext: String,
        badgeIcon: SmartNotificationBadgeIcon,
        deepLink: String,
        receivedAtMs: Long = System.currentTimeMillis(),
        isLockedContent: Boolean = false
    ) {
        if (isLockedContent) return
        val cleanTitle = title.trim().take(80)
        val cleanBody = body.trim().take(220)
        val cleanSubtext = subtext.trim().take(48)
        if (cleanTitle.isEmpty() && cleanBody.isEmpty()) return
        val safeDeepLink = SmartNotificationCta.fromDeepLink(deepLink).deepLink
        val safeReceivedAtMs = if (receivedAtMs > 0L) receivedAtMs else System.currentTimeMillis()

        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_TITLE, cleanTitle)
                .putString(KEY_BODY, cleanBody)
                .putString(KEY_SUBTEXT, cleanSubtext)
                .putString(KEY_BADGE_ICON, badgeIcon.wire)
                .putString(KEY_DEEP_LINK, safeDeepLink)
                .putLong(KEY_RECEIVED_AT_MS, safeReceivedAtMs)
                .apply()
        }

        val emblem = GlyphHighlightEmblem.fromWire(badgeIcon.wire) ?: GlyphHighlightEmblem.SUN
        GlyphSmartHighlightBridge.update(
            GlyphSmartHighlight(
                title = cleanTitle,
                body = cleanBody,
                subtext = cleanSubtext,
                emblem = emblem,
                deepLink = safeDeepLink
            )
        )
    }

    fun readLatest(
        context: Context,
        nowMs: Long = System.currentTimeMillis()
    ): SmartHighlightCache? = runCatching {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val receivedAtMs = prefs.getLong(KEY_RECEIVED_AT_MS, 0L)
        if (receivedAtMs <= 0L || (nowMs - receivedAtMs) > HIGHLIGHT_TTL_MS) {
            return@runCatching null
        }
        val title = prefs.getString(KEY_TITLE, "").orEmpty().trim()
        val body = prefs.getString(KEY_BODY, "").orEmpty().trim()
        if (title.isEmpty() && body.isEmpty()) return@runCatching null
        SmartHighlightCache(
            title = title,
            body = body,
            subtext = prefs.getString(KEY_SUBTEXT, "").orEmpty().trim(),
            badgeIcon = prefs.getString(KEY_BADGE_ICON, SmartNotificationBadgeIcon.SUN.wire)
                .orEmpty()
                .ifBlank { SmartNotificationBadgeIcon.SUN.wire },
            deepLink = SmartNotificationCta.fromDeepLink(
                prefs.getString(KEY_DEEP_LINK, SmartNotificationCta.OPEN_APP.deepLink)
            ).deepLink,
            receivedAtMs = receivedAtMs
        )
    }.getOrNull()

    fun hydrateBridge(context: Context) {
        val cached = readLatest(context)
        if (cached == null) {
            GlyphSmartHighlightBridge.clear()
            return
        }
        val emblem = GlyphHighlightEmblem.fromWire(cached.badgeIcon) ?: GlyphHighlightEmblem.SUN
        GlyphSmartHighlightBridge.update(
            GlyphSmartHighlight(
                title = cached.title,
                body = cached.body,
                subtext = cached.subtext,
                emblem = emblem,
                deepLink = cached.deepLink
            )
        )
    }

    fun clear(context: Context) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
        }
        GlyphSmartHighlightBridge.clear()
    }
}

/**
 * Rich Nothing OS–inspired Android notification shade renderer for Morgan's
 * Morning Greetings, Fun & Events, Activity & Stats, and Admin Broadcast channels.
 *
 * - Renders programmatic 128×128 circular Obsidian dot-matrix badge bitmaps in memory
 *   (LRU cached per [SmartNotificationBadgeIcon], zero APK PNG bloat).
 * - Posts immediately inline from FCM with ZERO Firestore fetches before `notify()`.
 * - Leaves `AppNotificationManager`'s existing chat, game, and call channels untouched.
 */
object RichNotificationRenderer {
    private const val TAG = "RichNotifRenderer"

    const val CHANNEL_MORNING_GREETINGS = "morgan_morning_greetings"
    const val CHANNEL_FUN_AND_EVENTS = "morgan_fun_and_events"
    const val CHANNEL_ACTIVITY_STATS = "morgan_activity_stats"
    const val CHANNEL_ADMIN_BROADCASTS = "morgan_admin_broadcasts"

    const val EXTRA_SMART_DEEP_LINK = "smart_deep_link"

    private const val GROUP_KEY_SMART_FEED = "morgan_smart_feed"
    private const val SUMMARY_SMART_NOTIFICATION_ID = 399_999
    private const val BASE_NOTIFICATION_ID = 410_000
    private const val BASE_REQUEST_CODE = 420_000

    private const val COLOR_NOTHING_RED = 0xFFD71921.toInt()
    private const val COLOR_OBSIDIAN_BASE = 0xFF141416.toInt()
    private const val COLOR_INNER_WELL = 0xFF0A0A0C.toInt()
    private const val COLOR_MACHINED_RING = 0xFF2F2F36.toInt()
    private const val COLOR_POCKET_OFF = 0x22FFFFFF
    private const val BADGE_SIZE_PX = 128

    private val SMART_CATEGORY_WIRES = setOf(
        SmartNotificationCategory.MORNING.wire,
        SmartNotificationCategory.FUN_EVENTS.wire,
        SmartNotificationCategory.ACTIVITY_STATS.wire,
        SmartNotificationCategory.ADMIN_BROADCAST.wire
    )

    private val SMART_CHANNEL_IDS = setOf(
        CHANNEL_MORNING_GREETINGS,
        CHANNEL_FUN_AND_EVENTS,
        CHANNEL_ACTIVITY_STATS,
        CHANNEL_ADMIN_BROADCASTS
    )

    private val badgeBitmapCache = LruCache<SmartNotificationBadgeIcon, Bitmap>(12)

    // Pre-allocated 7x7 LED pixel art (0 = unlit, 1 = white LED, 2 = Nothing Red #D71921 spark)
    private val MASK_SUN: Array<IntArray> = arrayOf(
        intArrayOf(0, 0, 0, 2, 0, 0, 0),
        intArrayOf(0, 1, 0, 0, 0, 1, 0),
        intArrayOf(0, 0, 1, 1, 1, 0, 0),
        intArrayOf(2, 0, 1, 2, 1, 0, 2),
        intArrayOf(0, 0, 1, 1, 1, 0, 0),
        intArrayOf(0, 1, 0, 0, 0, 1, 0),
        intArrayOf(0, 0, 0, 2, 0, 0, 0)
    )

    private val MASK_JOKE: Array<IntArray> = arrayOf(
        intArrayOf(0, 0, 1, 1, 1, 0, 2),
        intArrayOf(0, 1, 0, 0, 0, 1, 0),
        intArrayOf(1, 0, 1, 0, 1, 0, 1),
        intArrayOf(1, 0, 0, 0, 0, 0, 1),
        intArrayOf(1, 0, 2, 2, 2, 0, 1),
        intArrayOf(0, 1, 0, 1, 0, 1, 0),
        intArrayOf(0, 0, 1, 1, 1, 0, 0)
    )

    private val MASK_PARTY: Array<IntArray> = arrayOf(
        intArrayOf(0, 0, 0, 2, 0, 1, 0),
        intArrayOf(0, 0, 1, 0, 2, 0, 2),
        intArrayOf(0, 2, 0, 1, 0, 1, 0),
        intArrayOf(0, 0, 1, 0, 2, 0, 0),
        intArrayOf(0, 1, 1, 1, 0, 0, 0),
        intArrayOf(1, 1, 1, 0, 0, 0, 0),
        intArrayOf(1, 1, 0, 0, 0, 0, 0)
    )

    private val MASK_FIREWORK: Array<IntArray> = arrayOf(
        intArrayOf(2, 0, 0, 1, 0, 0, 2),
        intArrayOf(0, 1, 0, 2, 0, 1, 0),
        intArrayOf(0, 0, 2, 0, 2, 0, 0),
        intArrayOf(1, 2, 0, 2, 0, 2, 1),
        intArrayOf(0, 0, 2, 0, 2, 0, 0),
        intArrayOf(0, 1, 0, 2, 0, 1, 0),
        intArrayOf(2, 0, 0, 1, 0, 0, 2)
    )

    private val MASK_TROPHY: Array<IntArray> = arrayOf(
        intArrayOf(0, 1, 1, 1, 1, 1, 0),
        intArrayOf(1, 0, 1, 2, 1, 0, 1),
        intArrayOf(1, 0, 1, 1, 1, 0, 1),
        intArrayOf(0, 1, 1, 1, 1, 1, 0),
        intArrayOf(0, 0, 0, 1, 0, 0, 0),
        intArrayOf(0, 0, 1, 1, 1, 0, 0),
        intArrayOf(0, 1, 1, 2, 1, 1, 0)
    )

    private val MASK_DICE: Array<IntArray> = arrayOf(
        intArrayOf(0, 1, 1, 1, 1, 1, 0),
        intArrayOf(1, 0, 0, 0, 0, 0, 1),
        intArrayOf(1, 0, 1, 0, 1, 0, 1),
        intArrayOf(1, 0, 0, 2, 0, 0, 1),
        intArrayOf(1, 0, 1, 0, 1, 0, 1),
        intArrayOf(1, 0, 0, 0, 0, 0, 1),
        intArrayOf(0, 1, 1, 1, 1, 1, 0)
    )

    private val MASK_CHAT: Array<IntArray> = arrayOf(
        intArrayOf(0, 1, 1, 1, 1, 2, 0),
        intArrayOf(1, 0, 0, 0, 0, 2, 1),
        intArrayOf(1, 0, 1, 1, 1, 0, 1),
        intArrayOf(1, 0, 1, 1, 0, 0, 1),
        intArrayOf(1, 1, 0, 1, 1, 1, 0),
        intArrayOf(0, 1, 1, 0, 0, 0, 0),
        intArrayOf(0, 1, 0, 0, 0, 0, 0)
    )

    private val MASK_SNOW: Array<IntArray> = arrayOf(
        intArrayOf(0, 0, 0, 1, 0, 0, 0),
        intArrayOf(0, 1, 0, 1, 0, 1, 0),
        intArrayOf(0, 0, 1, 1, 1, 0, 0),
        intArrayOf(1, 1, 1, 2, 1, 1, 1),
        intArrayOf(0, 0, 1, 1, 1, 0, 0),
        intArrayOf(0, 1, 0, 1, 0, 1, 0),
        intArrayOf(0, 0, 0, 1, 0, 0, 0)
    )

    private val MASK_ICE_CREAM: Array<IntArray> = arrayOf(
        intArrayOf(0, 0, 0, 2, 0, 0, 0),
        intArrayOf(0, 0, 1, 1, 1, 0, 0),
        intArrayOf(0, 1, 1, 1, 1, 1, 0),
        intArrayOf(0, 1, 1, 1, 1, 1, 0),
        intArrayOf(0, 0, 1, 0, 1, 0, 0),
        intArrayOf(0, 0, 0, 1, 0, 0, 0),
        intArrayOf(0, 0, 0, 1, 0, 0, 0)
    )

    private fun maskFor(icon: SmartNotificationBadgeIcon): Array<IntArray> = when (icon) {
        SmartNotificationBadgeIcon.SUN -> MASK_SUN
        SmartNotificationBadgeIcon.JOKE -> MASK_JOKE
        SmartNotificationBadgeIcon.PARTY -> MASK_PARTY
        SmartNotificationBadgeIcon.FIREWORK -> MASK_FIREWORK
        SmartNotificationBadgeIcon.TROPHY -> MASK_TROPHY
        SmartNotificationBadgeIcon.DICE -> MASK_DICE
        SmartNotificationBadgeIcon.CHAT -> MASK_CHAT
        SmartNotificationBadgeIcon.SNOW -> MASK_SNOW
        SmartNotificationBadgeIcon.ICE_CREAM -> MASK_ICE_CREAM
    }

    /**
     * Registers the 4 dedicated smart-notification channels safely without modifying
     * existing chat, game, or call channels in `AppNotificationManager`.
     */
    fun createSmartChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val manager = context.applicationContext
                .getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val defaultSound = runCatching {
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            }.getOrNull()
            val soundAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val morningChannel = NotificationChannel(
                CHANNEL_MORNING_GREETINGS,
                "Morning Greetings",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Daily personalized good morning wishes and seasonal greetings"
                enableLights(true)
                lightColor = COLOR_NOTHING_RED
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(true)
                if (defaultSound != null) setSound(defaultSound, soundAttrs)
            }

            val funEventsChannel = NotificationChannel(
                CHANNEL_FUN_AND_EVENTS,
                "Fun, Jokes & Events",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Witty jokes, weekend vibes, New Year & festival wishes"
                enableVibration(true)
                enableLights(true)
                lightColor = COLOR_NOTHING_RED
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(true)
                if (defaultSound != null) setSound(defaultSound, soundAttrs)
            }

            val activityStatsChannel = NotificationChannel(
                CHANNEL_ACTIVITY_STATS,
                "Activity & Stats",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Weekly game stats, win streaks, and friendly check-in nudges"
                enableLights(true)
                lightColor = COLOR_NOTHING_RED
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(true)
                if (defaultSound != null) setSound(defaultSound, soundAttrs)
            }

            val adminBroadcastChannel = NotificationChannel(
                CHANNEL_ADMIN_BROADCASTS,
                "Admin Announcements",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Important announcements and special broadcasts from Morgan"
                enableVibration(true)
                enableLights(true)
                lightColor = COLOR_NOTHING_RED
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(true)
                if (defaultSound != null) setSound(defaultSound, soundAttrs)
            }

            manager.createNotificationChannel(morningChannel)
            manager.createNotificationChannel(funEventsChannel)
            manager.createNotificationChannel(activityStatsChannel)
            manager.createNotificationChannel(adminBroadcastChannel)
        }.onFailure { err ->
            Log.w(TAG, "createSmartChannels failed: ${err.message}")
        }
    }

    /**
     * Hydrates [GlyphSmartHighlightBridge] from cached SharedPreferences on app startup.
     */
    fun hydrateHighlightBridge(context: Context) {
        SmartHighlightStore.hydrateBridge(context)
    }

    /**
     * Returns true when an incoming FCM data map should be handled directly by
     * [showSmartNotification] instead of regular chat/call logic.
     */
    fun isSmartNotificationPayload(data: Map<String, String>): Boolean {
        val type = data["type"]?.trim().orEmpty()
        if (type.equals("SMART_NOTIFICATION", ignoreCase = true)) return true
        val rawCategory = data["category"]?.trim().orEmpty()
        if (rawCategory.isEmpty()) return false
        return rawCategory.uppercase(Locale.US) in SMART_CATEGORY_WIRES ||
            rawCategory.lowercase(Locale.US) in SMART_CHANNEL_IDS
    }

    /**
     * Renders a rich smart notification immediately inline with zero Firestore fetches.
     */
    fun showSmartNotification(
        context: Context,
        data: Map<String, String>,
        fallbackTitle: String? = null,
        fallbackBody: String? = null,
        currentUid: String? = null
    ) {
        val appCtx = context.applicationContext
        createSmartChannels(appCtx)

        val category = SmartNotificationCategory.fromWire(data["category"])
        val badgeIcon = SmartNotificationBadgeIcon.fromWire(data["badgeIcon"])
        val rawTitle = data["title"]?.trim().orEmpty()
            .ifBlank { fallbackTitle?.trim().orEmpty() }
            .ifBlank { defaultTitleFor(category) }
        val rawBody = data["body"]?.trim().orEmpty()
            .ifBlank { data["preview"]?.trim().orEmpty() }
            .ifBlank { fallbackBody?.trim().orEmpty() }
            .ifBlank { "Open Morgan for something fresh today." }
        val subtext = data["subtext"]?.trim().orEmpty()
            .ifBlank { defaultSubtextFor(category) }
            .uppercase(Locale.US)

        val primaryCta = SmartNotificationCta.fromDeepLink(data["deepLink"])
        val primaryLabel = data["ctaLabel"]?.trim().orEmpty()
            .ifBlank { primaryCta.label }
            .take(24)

        val priorityOverride = data["priorityOverride"]?.equals("true", ignoreCase = true) == true
        val remoteLocked = data["isLocked"]?.equals("true", ignoreCase = true) == true
        val payloadChatId = data["chatId"]?.trim().orEmpty()
        val isChatLocked = payloadChatId.isNotBlank() &&
            !currentUid.isNullOrBlank() &&
            ChatLockManager.isChatLockedLocally(appCtx, currentUid, payloadChatId)
        val isLockedContent = remoteLocked || isChatLocked

        // Strictly never display or cache locked chat content via smart notifications.
        val safeTitle = if (isLockedContent) "Morgan" else rawTitle
        val safeBody = if (isLockedContent) "Open Morgan to view your private update." else rawBody
        val safeSubtext = if (isLockedContent) "MORGAN • PRIVATE" else subtext

        // Cache non-locked highlight so opening Morgan echoes the matching emblem in the Glyph strip.
        SmartHighlightStore.saveHighlight(
            context = appCtx,
            title = safeTitle,
            body = safeBody,
            subtext = safeSubtext,
            badgeIcon = badgeIcon,
            deepLink = primaryCta.deepLink,
            receivedAtMs = System.currentTimeMillis(),
            isLockedContent = isLockedContent
        )

        if (!canPostNotifications(appCtx)) {
            Log.d(TAG, "Smart notification skipped: notifications permission disabled")
            return
        }
        val channelId = category.channelId
        if (!PermissionHelper.isNotificationChannelEnabled(appCtx, channelId)) {
            Log.d(TAG, "Smart notification skipped: channel $channelId disabled by user")
            return
        }

        val notifKey = data["notificationId"]?.trim().orEmpty()
            .ifBlank { data["notificationHash"]?.trim().orEmpty() }
            .ifBlank { "${category.wire}_${safeTitle}_${safeBody}".hashCode().toString() }
        val notificationId = BASE_NOTIFICATION_ID + (notifKey.hashCode() and 0x7FFF)
        val requestBase = BASE_REQUEST_CODE + ((notificationId and 0x7FFF) * 4)

        val contentIntent = buildDeepLinkPendingIntent(
            ctx = appCtx,
            requestCode = requestBase,
            deepLink = primaryCta.deepLink
        )

        val isHighPriority = priorityOverride ||
            category == SmartNotificationCategory.FUN_EVENTS ||
            category == SmartNotificationCategory.ADMIN_BROADCAST

        val largeIcon = getOrCreateBadgeBitmap(badgeIcon)

        val builder = NotificationCompat.Builder(appCtx, channelId)
            .setSmallIcon(R.drawable.ic_stat_morgan)
            .setLargeIcon(largeIcon)
            .setColor(COLOR_NOTHING_RED)
            .setContentTitle(safeTitle)
            .setContentText(safeBody)
            .setSubText(safeSubtext)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(safeTitle)
                    .bigText(safeBody)
                    .setSummaryText(safeSubtext)
            )
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setShowWhen(true)
            .setPriority(
                if (isHighPriority) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .setCategory(categoryTypeFor(category))
            .setVisibility(
                if (isLockedContent) NotificationCompat.VISIBILITY_PRIVATE
                else NotificationCompat.VISIBILITY_PUBLIC
            )
            .setGroup(GROUP_KEY_SMART_FEED)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)

        // Add 1-2 contextual quick-action buttons with DISTINCT request codes.
        builder.addAction(
            actionIconFor(primaryCta),
            primaryLabel,
            buildDeepLinkPendingIntent(appCtx, requestBase + 1, primaryCta.deepLink)
        )
        val secondaryCta = secondaryCtaFor(category, primaryCta)
        if (secondaryCta != null && secondaryCta != primaryCta) {
            builder.addAction(
                actionIconFor(secondaryCta),
                secondaryCta.label,
                buildDeepLinkPendingIntent(appCtx, requestBase + 2, secondaryCta.deepLink)
            )
        }

        val notificationManager = NotificationManagerCompat.from(appCtx)
        runCatching {
            notificationManager.notify(notificationId, builder.build())
            postOrUpdateGroupSummary(appCtx, channelId, safeTitle)
        }.onFailure { err ->
            Log.w(TAG, "Smart notification notify failed: ${err.message}")
        }
    }

    /**
     * Renders a crisp 128×128 circular Obsidian dot-matrix badge bitmap in memory,
     * cached per [SmartNotificationBadgeIcon] to avoid repeated allocations or APK PNG bloat.
     */
    fun getOrCreateBadgeBitmap(badgeIcon: SmartNotificationBadgeIcon): Bitmap {
        synchronized(badgeBitmapCache) {
            badgeBitmapCache.get(badgeIcon)?.let { existing ->
                if (!existing.isRecycled) return existing
            }
            val generated = renderDotMatrixBadgeBitmap(badgeIcon)
            badgeBitmapCache.put(badgeIcon, generated)
            return generated
        }
    }

    private fun renderDotMatrixBadgeBitmap(badgeIcon: SmartNotificationBadgeIcon): Bitmap {
        val size = BADGE_SIZE_PX
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f

        // Obsidian #141416 circular base
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_OBSIDIAN_BASE
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, size / 2f - 1f, basePaint)

        // Subtle machined bezel ring
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MACHINED_RING
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawCircle(cx, cy, size / 2f - 3f, ringPaint)

        // Top subtle machined specular arc
        val highlightArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(46, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 2f
            strokeCap = Paint.Cap.ROUND
        }
        val arcRect = RectF(5f, 5f, size - 5f, size - 5f)
        canvas.drawArc(arcRect, 208f, 124f, false, highlightArcPaint)

        // Recessed inner matrix plate
        val wellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INNER_WELL
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, size * 0.40f, wellPaint)

        // 7x7 LED pixel art
        val grid = 7
        val matrixSpan = size * 0.56f
        val cell = matrixSpan / grid
        val startX = cx - matrixSpan / 2f
        val startY = cy - matrixSpan / 2f
        val pocketRadius = cell * 0.30f
        val whiteLedRadius = cell * 0.35f
        val redLedRadius = cell * 0.38f

        val pocketPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_POCKET_OFF
            style = Paint.Style.FILL
        }
        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val redPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_NOTHING_RED
            style = Paint.Style.FILL
        }

        val mask = maskFor(badgeIcon)
        for (r in 0 until grid) {
            for (c in 0 until grid) {
                val px = startX + c * cell + cell / 2f
                val py = startY + r * cell + cell / 2f
                when (mask[r][c]) {
                    2 -> canvas.drawCircle(px, py, redLedRadius, redPaint)
                    1 -> canvas.drawCircle(px, py, whiteLedRadius, whitePaint)
                    else -> canvas.drawCircle(px, py, pocketRadius, pocketPaint)
                }
            }
        }

        // Signature Nothing Red corner status spark on outer rim
        canvas.drawCircle(size * 0.80f, size * 0.21f, 5f, redPaint)

        return bmp
    }

    private fun postOrUpdateGroupSummary(
        ctx: Context,
        channelId: String,
        latestTitle: String
    ) {
        val systemNm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val activeSmart = try {
            systemNm.activeNotifications?.filter { sbn ->
                sbn.id != SUMMARY_SMART_NOTIFICATION_ID &&
                    sbn.notification?.group == GROUP_KEY_SMART_FEED
            }.orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Throwable) {
            emptyList()
        }

        if (activeSmart.size < 2) return

        val inboxStyle = NotificationCompat.InboxStyle()
            .setBigContentTitle("Morgan")
            .setSummaryText("${activeSmart.size} smart updates")

        val lines = activeSmart
            .sortedByDescending { it.postTime }
            .take(5)
            .mapNotNull { sbn ->
                sbn.notification?.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
            }
            .ifEmpty { listOf(latestTitle) }
        lines.forEach { inboxStyle.addLine(it) }

        val summaryPendingIntent = buildDeepLinkPendingIntent(
            ctx = ctx,
            requestCode = SUMMARY_SMART_NOTIFICATION_ID,
            deepLink = SmartNotificationCta.OPEN_APP.deepLink
        )

        val summary = NotificationCompat.Builder(ctx, channelId)
            .setSmallIcon(R.drawable.ic_stat_morgan)
            .setColor(COLOR_NOTHING_RED)
            .setContentTitle("Morgan")
            .setContentText("${activeSmart.size} updates waiting")
            .setSubText("MORGAN • SMART FEED")
            .setStyle(inboxStyle)
            .setGroup(GROUP_KEY_SMART_FEED)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setAutoCancel(true)
            .setContentIntent(summaryPendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(ctx).notify(SUMMARY_SMART_NOTIFICATION_ID, summary)
        }
    }

    private fun buildDeepLinkPendingIntent(
        ctx: Context,
        requestCode: Int,
        deepLink: String
    ): PendingIntent {
        val intent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_SMART_DEEP_LINK, deepLink)
        }
        return PendingIntent.getActivity(
            ctx,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun secondaryCtaFor(
        category: SmartNotificationCategory,
        primary: SmartNotificationCta
    ): SmartNotificationCta? = when (primary) {
        SmartNotificationCta.PLAY_LUDO,
        SmartNotificationCta.PLAY_TTT,
        SmartNotificationCta.PLAY_CHESS -> SmartNotificationCta.VIEW_HISTORY
        SmartNotificationCta.VIEW_HISTORY,
        SmartNotificationCta.OPEN_CHATS -> SmartNotificationCta.PLAY_LUDO
        SmartNotificationCta.OPEN_APP -> when (category) {
            SmartNotificationCategory.MORNING -> SmartNotificationCta.OPEN_CHATS
            SmartNotificationCategory.FUN_EVENTS -> SmartNotificationCta.PLAY_LUDO
            SmartNotificationCategory.ACTIVITY_STATS -> SmartNotificationCta.VIEW_HISTORY
            SmartNotificationCategory.ADMIN_BROADCAST -> SmartNotificationCta.OPEN_CHATS
        }
    }

    private fun actionIconFor(cta: SmartNotificationCta): Int = when (cta) {
        SmartNotificationCta.PLAY_LUDO,
        SmartNotificationCta.PLAY_TTT,
        SmartNotificationCta.PLAY_CHESS -> R.drawable.ic_notif_play
        SmartNotificationCta.OPEN_CHATS,
        SmartNotificationCta.VIEW_HISTORY,
        SmartNotificationCta.OPEN_APP -> R.drawable.ic_stat_morgan
    }

    private fun categoryTypeFor(category: SmartNotificationCategory): String = when (category) {
        SmartNotificationCategory.MORNING -> NotificationCompat.CATEGORY_RECOMMENDATION
        SmartNotificationCategory.FUN_EVENTS -> NotificationCompat.CATEGORY_EVENT
        SmartNotificationCategory.ACTIVITY_STATS -> NotificationCompat.CATEGORY_STATUS
        SmartNotificationCategory.ADMIN_BROADCAST -> NotificationCompat.CATEGORY_PROMO
    }

    private fun defaultTitleFor(category: SmartNotificationCategory): String = when (category) {
        SmartNotificationCategory.MORNING -> "Good morning!"
        SmartNotificationCategory.FUN_EVENTS -> "Fresh from Morgan"
        SmartNotificationCategory.ACTIVITY_STATS -> "Your Morgan stats"
        SmartNotificationCategory.ADMIN_BROADCAST -> "Morgan Announcement"
    }

    private fun defaultSubtextFor(category: SmartNotificationCategory): String = when (category) {
        SmartNotificationCategory.MORNING -> "MORGAN • GOOD MORNING"
        SmartNotificationCategory.FUN_EVENTS -> "MORGAN • FUN & EVENTS"
        SmartNotificationCategory.ACTIVITY_STATS -> "MORGAN • YOUR STATS"
        SmartNotificationCategory.ADMIN_BROADCAST -> "MORGAN • ANNOUNCEMENT"
    }

    private fun canPostNotifications(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                ctx,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }
}
