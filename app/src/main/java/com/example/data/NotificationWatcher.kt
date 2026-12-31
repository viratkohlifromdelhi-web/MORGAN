package com.example.data

import android.content.Context
import android.util.Log
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.tasks.await

/**
 * App-scoped real-time listener that watches:
 * 1. Firestore `chats` where `participantIds` contains `myUid` -> fires heads-up message notifications.
 * 2. RTDB `ludoInvites/{myUid}` -> fires heads-up Ludo room invite notifications.
 * 3. RTDB `ludoRooms/{hostedRoomCode}/players` -> notifies host when a friend joins their waiting room.
 */
object NotificationWatcher {
    private const val TAG = "NotificationWatcher"
    private const val STALE_INVITE_MS = 120_000L
    private const val WATERMARK_PREFS = "morgan_notif_watermarks_v1"
    private const val KEY_BASELINE_PREFIX = "baseline_ready_"
    private const val KEY_LAST_SWEEP_PREFIX = "last_bg_sweep_ms_"
    private const val DEFAULT_SWEEP_COOLDOWN_MS = 45L * 60L * 1_000L
    private const val MISSED_MESSAGE_WINDOW_MS = 12L * 60L * 60L * 1_000L

    @Volatile
    private var appContextRef: Context? = null

    @Volatile
    private var activeUid: String? = null

    private var chatsRegistration: ListenerRegistration? = null
    private var chatsHydrated = false
    private val lastNotifiedChatTs = ConcurrentHashMap<String, Long>()
    private val lastDeliveryAckSignature = ConcurrentHashMap<String, String>()

    private var invitesRef: DatabaseReference? = null
    private var invitesListener: ChildEventListener? = null
    private val seenInviteIds = ConcurrentHashMap.newKeySet<String>()

    private var snakesInvitesRef: DatabaseReference? = null
    private var snakesInvitesListener: ChildEventListener? = null
    private val seenSnakesInviteIds = ConcurrentHashMap.newKeySet<String>()

    private var chessInvitesRef: DatabaseReference? = null
    private var chessInvitesListener: ChildEventListener? = null
    private val seenChessInviteIds = ConcurrentHashMap.newKeySet<String>()

    private var dotsInvitesRef: DatabaseReference? = null
    private var dotsInvitesListener: ChildEventListener? = null
    private val seenDotsInviteIds = ConcurrentHashMap.newKeySet<String>()

    private var hostedRoomCode: String? = null
    private var hostedPlayersRef: DatabaseReference? = null
    private var hostedPlayersListener: ChildEventListener? = null
    private val seenHostedPlayerUids = ConcurrentHashMap.newKeySet<String>()

    @Synchronized
    fun start(context: Context, uid: String) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return
        val appCtx = context.applicationContext
        appContextRef = appCtx
        AppNotificationManager.init(appCtx)
        if (activeUid == cleanUid && chatsRegistration != null && invitesListener != null) {
            return
        }
        stop(clearPersistedWatermarks = false, context = appCtx)
        activeUid = cleanUid
        loadPersistedWatermarks(appCtx, cleanUid)
        startChatsWatcher(appCtx, cleanUid)
        startLudoInvitesWatcher(cleanUid)
        startSnakesInvitesWatcher(cleanUid)
        startChessInvitesWatcher(cleanUid)
        startDotsInvitesWatcher(cleanUid)
    }

    @Synchronized
    fun stop(clearPersistedWatermarks: Boolean = false, context: Context? = appContextRef) {
        val prevUid = activeUid
        chatsRegistration?.remove()
        chatsRegistration = null
        chatsHydrated = false
        lastNotifiedChatTs.clear()
        lastDeliveryAckSignature.clear()
        if (clearPersistedWatermarks && context != null && !prevUid.isNullOrBlank()) {
            clearWatermarksForUser(context.applicationContext, prevUid)
        }

        val invRef = invitesRef
        val invListener = invitesListener
        if (invRef != null && invListener != null) {
            runCatching { invRef.removeEventListener(invListener) }
        }
        invitesRef = null
        invitesListener = null
        seenInviteIds.clear()

        val sRef = snakesInvitesRef
        val sListener = snakesInvitesListener
        if (sRef != null && sListener != null) {
            runCatching { sRef.removeEventListener(sListener) }
        }
        snakesInvitesRef = null
        snakesInvitesListener = null
        seenSnakesInviteIds.clear()

        val cRef = chessInvitesRef
        val cListener = chessInvitesListener
        if (cRef != null && cListener != null) {
            runCatching { cRef.removeEventListener(cListener) }
        }
        chessInvitesRef = null
        chessInvitesListener = null
        seenChessInviteIds.clear()

        val dRef = dotsInvitesRef
        val dListener = dotsInvitesListener
        if (dRef != null && dListener != null) {
            runCatching { dRef.removeEventListener(dListener) }
        }
        dotsInvitesRef = null
        dotsInvitesListener = null
        seenDotsInviteIds.clear()

        stopHostedRoomWatcher()
        activeUid = null
        AppNotificationManager.clearActiveScreenState()
    }

    @Synchronized
    fun watchHostedLudoRoom(roomCode: String?) {
        val normalized = roomCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        if (normalized == hostedRoomCode) return
        stopHostedRoomWatcher()
        val uid = activeUid ?: return
        if (normalized == null) return

        val db = runCatching { FirebaseProvider.rtdb() }.getOrNull() ?: return
        val ref = db.getReference("ludoRooms").child(normalized).child("players")
        hostedRoomCode = normalized
        seenHostedPlayerUids.clear()
        seenHostedPlayerUids.add(uid)

        val listener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                val playerUid = snapshot.key?.trim().orEmpty()
                if (playerUid.isBlank() || playerUid == uid) return
                if (!seenHostedPlayerUids.add(playerUid)) return
                val displayName = (snapshot.child("displayName").value as? String)?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: (snapshot.child("username").value as? String)?.trim()?.takeIf { it.isNotBlank() }
                    ?: "A friend"
                AppNotificationManager.showLudoRoomNotification(
                    roomCode = normalized,
                    title = "$displayName joined Ludo!",
                    body = "Room #$normalized is ready — tap to jump back onto the board.",
                    modeLabel = "Hosted Match",
                    isJoinAlert = true
                )
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onChildRemoved(snapshot: DataSnapshot) {
                snapshot.key?.let { seenHostedPlayerUids.remove(it) }
            }
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Hosted room players watcher cancelled: ${error.message}")
            }
        }
        ref.addChildEventListener(listener)
        hostedPlayersRef = ref
        hostedPlayersListener = listener
    }

    private fun stopHostedRoomWatcher() {
        val ref = hostedPlayersRef
        val listener = hostedPlayersListener
        if (ref != null && listener != null) {
            runCatching { ref.removeEventListener(listener) }
        }
        hostedPlayersRef = null
        hostedPlayersListener = null
        hostedRoomCode = null
        seenHostedPlayerUids.clear()
    }

    fun recordExternalPushWatermark(context: Context, uid: String, chatId: String, ts: Long) {
        val cleanUid = uid.trim()
        val cleanChatId = chatId.trim()
        if (cleanUid.isBlank() || cleanChatId.isBlank() || ts <= 0L) return
        val appCtx = context.applicationContext
        val existing = lastNotifiedChatTs[cleanChatId] ?: 0L
        if (ts > existing) {
            recordWatermark(appCtx, cleanUid, cleanChatId, ts)
        }
        markPersistedBaselineReady(appCtx, cleanUid)
    }

    /**
     * Guaranteed one-shot background sweep executed by `MorganSyncWatchdogJobService`.
     * Queries live chats directly from Firestore, commits `deliveredTo` / `status = "delivered"` (✓✓)
     * batches before returning, and fires rich notifications for any unread incoming messages that
     * arrived while the process was stopped.
     */
    fun shouldRunBackgroundSweep(
        context: Context,
        uid: String,
        minIntervalMs: Long = DEFAULT_SWEEP_COOLDOWN_MS
    ): Boolean {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return false
        val lastMs = runCatching {
            context.applicationContext
                .getSharedPreferences(WATERMARK_PREFS, Context.MODE_PRIVATE)
                .getLong(KEY_LAST_SWEEP_PREFIX + cleanUid, 0L)
        }.getOrDefault(0L)
        return (System.currentTimeMillis() - lastMs) >= minIntervalMs
    }

    private fun markBackgroundSweepRan(context: Context, uid: String) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(WATERMARK_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_LAST_SWEEP_PREFIX + uid.trim(), System.currentTimeMillis())
                .apply()
        }
    }

    suspend fun runOneShotBackgroundSweep(
        context: Context,
        uid: String,
        force: Boolean = false
    ) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return
        val appCtx = context.applicationContext
        if (!force && !shouldRunBackgroundSweep(appCtx, cleanUid)) {
            return
        }
        appContextRef = appCtx
        FirebaseProvider.ensureInitialized(appCtx)
        AppNotificationManager.init(appCtx)

        val authUid = FirebaseProvider.getAuth(appCtx).getOrNull()?.currentUser?.uid
        if (authUid.isNullOrBlank() || authUid != cleanUid) return

        val db = FirebaseProvider.getFirestore(appCtx).getOrNull() ?: return
        loadPersistedWatermarks(appCtx, cleanUid)
        val hasBaseline = hasPersistedBaseline(appCtx, cleanUid)

        val snapshot = runCatching {
            db.collection("chats")
                .whereArrayContains("participantIds", cleanUid)
                .limit(100L)
                .get(Source.DEFAULT)
                .await()
        }.getOrNull() ?: return

        markBackgroundSweepRan(appCtx, cleanUid)
        sweepChatDocuments(appCtx, db, cleanUid, snapshot.documents, hasBaseline)
    }

    internal suspend fun sweepChatDocuments(
        appCtx: Context,
        db: FirebaseFirestore,
        cleanUid: String,
        docs: List<DocumentSnapshot>,
        hasBaseline: Boolean = hasPersistedBaseline(appCtx, cleanUid)
    ) {
        loadPersistedWatermarks(appCtx, cleanUid)
        val now = System.currentTimeMillis()
        docs.forEach { doc ->
            val msgTs = extractChatLastMessageTs(doc)
            runCatching {
                acknowledgePendingDeliveryForChatBlocking(db, doc, cleanUid, msgTs)
            }
            val prevTs = lastNotifiedChatTs[doc.id] ?: 0L
            if (!hasBaseline) {
                if (msgTs > prevTs) {
                    recordWatermark(appCtx, cleanUid, doc.id, msgTs)
                }
            } else if (msgTs > prevTs) {
                recordWatermark(appCtx, cleanUid, doc.id, msgTs)
                maybeNotifyIncomingChatDoc(doc, cleanUid, msgTs, now)
            }
        }
        if (!hasBaseline) {
            markPersistedBaselineReady(appCtx, cleanUid)
        }
        markBackgroundSweepRan(appCtx, cleanUid)
    }

    private fun startChatsWatcher(appCtx: Context, myUid: String) {
        val db = FirebaseProvider.getFirestore(appCtx).getOrNull() ?: return
        chatsHydrated = false
        lastDeliveryAckSignature.clear()
        val hadPersistedBaseline = hasPersistedBaseline(appCtx, myUid)

        chatsRegistration = db.collection("chats")
            .whereArrayContains("participantIds", myUid)
            .limit(100L)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    if (error != null) Log.w(TAG, "Chats notification listener error: ${error.message}")
                    return@addSnapshotListener
                }
                val now = System.currentTimeMillis()
                if (!chatsHydrated) {
                    chatsHydrated = true
                    snapshot.documents.forEach { doc ->
                        val ts = extractChatLastMessageTs(doc)
                        val prevTs = lastNotifiedChatTs[doc.id] ?: 0L
                        // Always acknowledge any undelivered incoming messages globally on sync (✓✓)
                        acknowledgePendingDeliveryForChat(db, doc, myUid, ts)

                        if (hadPersistedBaseline && ts > prevTs) {
                            recordWatermark(appCtx, myUid, doc.id, ts)
                            // Fire notifications for unread messages that arrived while app was killed
                            maybeNotifyIncomingChatDoc(doc, myUid, ts, now)
                        } else if (ts > prevTs) {
                            recordWatermark(appCtx, myUid, doc.id, ts)
                        }
                    }
                    if (!hadPersistedBaseline) {
                        markPersistedBaselineReady(appCtx, myUid)
                    }
                    return@addSnapshotListener
                }

                snapshot.documentChanges.forEach { change ->
                    val doc = change.document
                    val chatId = doc.id
                    val msgTs = extractChatLastMessageTs(doc).let { if (it > 0L) it else now }

                    // Avoid racing a separate `delivered` write against the open chat's atomic read+delivered update.
                    if (!ActiveChatTracker.isViewingChatInForeground(chatId)) {
                        acknowledgePendingDeliveryForChat(db, doc, myUid, msgTs)
                    }

                    val prevTs = lastNotifiedChatTs[chatId] ?: 0L
                    if (msgTs <= prevTs) return@forEach
                    recordWatermark(appCtx, myUid, chatId, msgTs)
                    maybeNotifyIncomingChatDoc(doc, myUid, msgTs, now)
                }
            }
    }

    private fun extractChatLastMessageTs(doc: DocumentSnapshot): Long {
        return doc.getTimestamp("lastMessageAt")?.toDate()?.time
            ?: doc.getTimestamp("lastMessageTime")?.toDate()?.time
            ?: doc.getLong("lastMessageTimestampMs")
            ?: 0L
    }

    private fun maybeNotifyIncomingChatDoc(
        doc: DocumentSnapshot,
        myUid: String,
        msgTs: Long,
        nowMs: Long
    ) {
        if (doc.getBoolean("deletedForEveryone") == true) return
        val mutedList = (doc.get("mutedBy") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
        if (myUid in mutedList) return

        val senderId = doc.getString("lastMessageSenderId").orEmpty()
        if (senderId.isBlank() || senderId == myUid || senderId == ChatSchemaConstants.SYSTEM_SENDER_ID) return
        if (msgTs > 0L && nowMs - msgTs > MISSED_MESSAGE_WINDOW_MS) return
        if (ActiveChatTracker.isViewingChatInForeground(doc.id)) return
        val watcherCtx = appContextRef
        if (watcherCtx != null && ActiveChatTracker.hasSeenMessage(watcherCtx, doc.id, "", msgTs)) {
            return
        }

        @Suppress("UNCHECKED_CAST")
        val unreadMap = doc.get("unreadCount") as? Map<String, Any?>
        val myUnread = (unreadMap?.get(myUid) as? Number)?.toInt()
        if (myUnread != null && myUnread <= 0 && !AppNotificationManager.isAppInForeground) {
            return
        }

        val isLockedLocally = watcherCtx != null && ChatLockManager.isChatLockedLocally(watcherCtx, myUid, doc.id)
        val preview = if (isLockedLocally) {
            "New message in a locked chat"
        } else {
            doc.getString("lastMessageText")?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: "New message"
        }
        val isGroup = doc.getBoolean("isGroup") == true
        val groupName = doc.getString("groupName")?.trim().orEmpty()
        @Suppress("UNCHECKED_CAST")
        val participantInfo = doc.get("participantInfo") as? Map<String, Any?>
        @Suppress("UNCHECKED_CAST")
        val senderMap = participantInfo?.get(senderId) as? Map<String, Any?>
        val senderDisplay = (senderMap?.get("displayName") as? String)?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: (senderMap?.get("username") as? String)?.trim()?.takeIf { it.isNotBlank() }
            ?: "Morgan Friend"
        val senderPhotoUrl = (senderMap?.get("photoURL") as? String)?.trim().orEmpty()

        AppNotificationManager.showMessageNotification(
            chatId = doc.id,
            senderName = senderDisplay,
            previewText = preview,
            senderUid = senderId,
            senderPhotoUrl = senderPhotoUrl,
            isGroup = isGroup,
            groupName = groupName,
            timestampMs = msgTs
        )
    }

    private fun loadPersistedWatermarks(context: Context, uid: String) {
        val prefs = runCatching {
            context.getSharedPreferences(WATERMARK_PREFS, Context.MODE_PRIVATE)
        }.getOrNull() ?: return
        val prefix = "$uid:"
        prefs.all.forEach { (key, value) ->
            if (key.startsWith(prefix) && value is Long) {
                val chatId = key.removePrefix(prefix)
                if (chatId.isNotBlank()) {
                    val existing = lastNotifiedChatTs[chatId] ?: 0L
                    if (value > existing) lastNotifiedChatTs[chatId] = value
                }
            }
        }
    }

    private fun recordWatermark(context: Context, uid: String, chatId: String, ts: Long) {
        if (chatId.isBlank() || ts <= 0L) return
        lastNotifiedChatTs[chatId] = ts
        runCatching {
            context.getSharedPreferences(WATERMARK_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putLong("$uid:$chatId", ts)
                .apply()
        }
    }

    private fun hasPersistedBaseline(context: Context, uid: String): Boolean = runCatching {
        context.getSharedPreferences(WATERMARK_PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_BASELINE_PREFIX + uid, false)
    }.getOrDefault(false)

    private fun markPersistedBaselineReady(context: Context, uid: String) {
        runCatching {
            context.getSharedPreferences(WATERMARK_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_BASELINE_PREFIX + uid, true)
                .apply()
        }
    }

    private fun clearWatermarksForUser(context: Context, uid: String) {
        runCatching {
            val prefs = context.getSharedPreferences(WATERMARK_PREFS, Context.MODE_PRIVATE)
            val editor = prefs.edit()
            val prefix = "$uid:"
            prefs.all.keys.forEach { key ->
                if (key.startsWith(prefix) || key == KEY_BASELINE_PREFIX + uid) {
                    editor.remove(key)
                }
            }
            editor.apply()
        }
    }

    private suspend fun acknowledgePendingDeliveryForChatBlocking(
        db: FirebaseFirestore,
        chatDoc: DocumentSnapshot,
        myUid: String,
        lastMsgTsMs: Long
    ) {
        if (chatDoc.getBoolean("deletedForEveryone") == true) return
        val chatId = chatDoc.id
        val lastSenderId = chatDoc.getString("lastMessageSenderId").orEmpty()
        @Suppress("UNCHECKED_CAST")
        val unreadMap = chatDoc.get("unreadCount") as? Map<String, Any?>
        val myUnread = (unreadMap?.get(myUid) as? Number)?.toInt() ?: 0
        val isIncomingLast = lastSenderId.isNotBlank() &&
            lastSenderId != myUid &&
            lastSenderId != ChatSchemaConstants.SYSTEM_SENDER_ID
        if (!isIncomingLast && myUnread <= 0) return

        @Suppress("UNCHECKED_CAST")
        val deliveryCursors = chatDoc.get("deliveryCursors") as? Map<String, Any?>
        val existingCursor = (deliveryCursors?.get(myUid) as? Number)?.toLong() ?: 0L
        val lastStatus = chatDoc.getString("lastMessageStatus").orEmpty()
        val alreadyAcked = lastMsgTsMs > 0L && existingCursor >= lastMsgTsMs
        val isStatusSettled = lastStatus.equals("delivered", ignoreCase = true) ||
            lastStatus.equals("read", ignoreCase = true)
        if (alreadyAcked && (isStatusSettled || myUnread <= 0)) {
            return
        }
        val signature = "$lastMsgTsMs:$myUnread:$lastSenderId:$lastStatus"
        if (alreadyAcked && lastDeliveryAckSignature[chatId] == signature) {
            return
        }
        lastDeliveryAckSignature[chatId] = signature

        val isGroup = chatDoc.getBoolean("isGroup") == true
        val participantIds = (chatDoc.get("participantIds") as? List<*>)
            ?.mapNotNull { it as? String }
            ?.filter { it.isNotBlank() }
            .orEmpty()

        val msgSnapshot = db.collection("chats")
            .document(chatId)
            .collection("messages")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(10)
            .get(Source.DEFAULT)
            .await()

        val now = System.currentTimeMillis()
        val batch = db.batch()
        var hasWrites = false
        var newestIncomingTs = lastMsgTsMs

        msgSnapshot.documents.forEach { msgDoc ->
            val senderId = msgDoc.getString("senderId").orEmpty()
            if (senderId.isBlank() || senderId == myUid || senderId == ChatSchemaConstants.SYSTEM_SENDER_ID) {
                return@forEach
            }
            val createdMs = msgDoc.getTimestamp("createdAt")?.toDate()?.time ?: 0L
            if (createdMs > newestIncomingTs) newestIncomingTs = createdMs

            @Suppress("UNCHECKED_CAST")
            val deliveredTo = msgDoc.get("deliveredTo") as? Map<String, Any?>
            @Suppress("UNCHECKED_CAST")
            val readBy = msgDoc.get("readBy") as? Map<String, Any?>
            val alreadyDelivered = ((deliveredTo?.get(myUid) as? Number)?.toLong() ?: 0L) > 0L
            val alreadyRead = ((readBy?.get(myUid) as? Number)?.toLong() ?: 0L) > 0L
            if (!alreadyDelivered && !alreadyRead) {
                val updates = mutableMapOf<String, Any>("deliveredTo.$myUid" to now)
                val existingDeliveredAt = (msgDoc.get("deliveredAt") as? Number)?.toLong() ?: 0L
                if (existingDeliveredAt <= 0L) {
                    updates["deliveredAt"] = now
                }
                val currentStatus = msgDoc.getString("status").orEmpty()
                val otherRecipients = participantIds.filter { it != senderId }
                val allRecipientsDeliveredAfter = if (!isGroup) {
                    true
                } else {
                    otherRecipients.isNotEmpty() && otherRecipients.all { uid ->
                        uid == myUid ||
                            ((deliveredTo?.get(uid) as? Number)?.toLong() ?: 0L) > 0L ||
                            ((readBy?.get(uid) as? Number)?.toLong() ?: 0L) > 0L
                    }
                }
                if ((currentStatus.isBlank() || currentStatus.equals("sent", ignoreCase = true)) && allRecipientsDeliveredAfter) {
                    updates["status"] = "delivered"
                }
                batch.update(msgDoc.reference, updates)
                hasWrites = true
            }
        }

        val targetCursor = maxOf(newestIncomingTs, now)
        if (targetCursor > existingCursor || (isIncomingLast && !isGroup && (lastStatus.isBlank() || lastStatus.equals("sent", ignoreCase = true)))) {
            val chatUpdates = mutableMapOf<String, Any>(
                "deliveryCursors.$myUid" to maxOf(targetCursor, existingCursor)
            )
            if (isIncomingLast && !isGroup && (lastStatus.isBlank() || lastStatus.equals("sent", ignoreCase = true))) {
                chatUpdates["lastMessageStatus"] = "delivered"
            }
            batch.update(db.collection("chats").document(chatId), chatUpdates)
            hasWrites = true
        }

        if (hasWrites) {
            batch.commit().await()
        }
    }

    /**
     * Global recipient delivery acknowledger: flips sender ticks from Sent (✓) to Delivered (✓✓)
     * as soon as the recipient device receives the chat update — even on Home, World, or Ludo
     * before the conversation is ever opened.
     */
    private fun acknowledgePendingDeliveryForChat(
        db: FirebaseFirestore,
        chatDoc: DocumentSnapshot,
        myUid: String,
        lastMsgTsMs: Long
    ) {
        if (chatDoc.getBoolean("deletedForEveryone") == true) return
        val chatId = chatDoc.id
        val lastSenderId = chatDoc.getString("lastMessageSenderId").orEmpty()
        @Suppress("UNCHECKED_CAST")
        val unreadMap = chatDoc.get("unreadCount") as? Map<String, Any?>
        val myUnread = (unreadMap?.get(myUid) as? Number)?.toInt() ?: 0
        val isIncomingLast = lastSenderId.isNotBlank() &&
            lastSenderId != myUid &&
            lastSenderId != ChatSchemaConstants.SYSTEM_SENDER_ID
        if (!isIncomingLast && myUnread <= 0) return

        @Suppress("UNCHECKED_CAST")
        val deliveryCursors = chatDoc.get("deliveryCursors") as? Map<String, Any?>
        val existingCursor = (deliveryCursors?.get(myUid) as? Number)?.toLong() ?: 0L
        val lastStatus = chatDoc.getString("lastMessageStatus").orEmpty()
        val alreadyAcked = lastMsgTsMs > 0L && existingCursor >= lastMsgTsMs
        val isStatusSettled = lastStatus.equals("delivered", ignoreCase = true) ||
            lastStatus.equals("read", ignoreCase = true)
        if (alreadyAcked && (isStatusSettled || myUnread <= 0)) {
            return
        }
        val signature = "$lastMsgTsMs:$myUnread:$lastSenderId:$lastStatus"
        if (alreadyAcked && lastDeliveryAckSignature[chatId] == signature) {
            return
        }
        lastDeliveryAckSignature[chatId] = signature

        val isGroup = chatDoc.getBoolean("isGroup") == true
        val participantIds = (chatDoc.get("participantIds") as? List<*>)
            ?.mapNotNull { it as? String }
            ?.filter { it.isNotBlank() }
            .orEmpty()

        db.collection("chats")
            .document(chatId)
            .collection("messages")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(10)
            .get(Source.DEFAULT)
            .addOnSuccessListener { msgSnapshot ->
                try {
                    val now = System.currentTimeMillis()
                    val batch = db.batch()
                    var hasWrites = false
                    var newestIncomingTs = lastMsgTsMs

                    msgSnapshot.documents.forEach { msgDoc ->
                        val senderId = msgDoc.getString("senderId").orEmpty()
                        if (senderId.isBlank() || senderId == myUid || senderId == ChatSchemaConstants.SYSTEM_SENDER_ID) {
                            return@forEach
                        }
                        val createdMs = msgDoc.getTimestamp("createdAt")?.toDate()?.time ?: 0L
                        if (createdMs > newestIncomingTs) newestIncomingTs = createdMs

                        @Suppress("UNCHECKED_CAST")
                        val deliveredTo = msgDoc.get("deliveredTo") as? Map<String, Any?>
                        @Suppress("UNCHECKED_CAST")
                        val readBy = msgDoc.get("readBy") as? Map<String, Any?>
                        val alreadyDelivered = ((deliveredTo?.get(myUid) as? Number)?.toLong() ?: 0L) > 0L
                        val alreadyRead = ((readBy?.get(myUid) as? Number)?.toLong() ?: 0L) > 0L
                        if (!alreadyDelivered && !alreadyRead) {
                            val updates = mutableMapOf<String, Any>(
                                "deliveredTo.$myUid" to now
                            )
                            val existingDeliveredAt = (msgDoc.get("deliveredAt") as? Number)?.toLong() ?: 0L
                            if (existingDeliveredAt <= 0L) {
                                updates["deliveredAt"] = now
                            }
                            val currentStatus = msgDoc.getString("status").orEmpty()
                            val otherRecipients = participantIds.filter { it != senderId }
                            val allRecipientsDeliveredAfter = if (!isGroup) {
                                true
                            } else {
                                otherRecipients.isNotEmpty() && otherRecipients.all { uid ->
                                    uid == myUid ||
                                        ((deliveredTo?.get(uid) as? Number)?.toLong() ?: 0L) > 0L ||
                                        ((readBy?.get(uid) as? Number)?.toLong() ?: 0L) > 0L
                                }
                            }
                            if ((currentStatus.isBlank() || currentStatus.equals("sent", ignoreCase = true)) && allRecipientsDeliveredAfter) {
                                updates["status"] = "delivered"
                            }
                            batch.update(msgDoc.reference, updates)
                            hasWrites = true
                        }
                    }

                    val targetCursor = maxOf(newestIncomingTs, now)
                    if (targetCursor > existingCursor || (isIncomingLast && !isGroup && (lastStatus.isBlank() || lastStatus.equals("sent", ignoreCase = true)))) {
                        val chatUpdates = mutableMapOf<String, Any>(
                            "deliveryCursors.$myUid" to maxOf(targetCursor, existingCursor)
                        )
                        if (isIncomingLast && !isGroup && (lastStatus.isBlank() || lastStatus.equals("sent", ignoreCase = true))) {
                            chatUpdates["lastMessageStatus"] = "delivered"
                        }
                        batch.update(db.collection("chats").document(chatId), chatUpdates)
                        hasWrites = true
                    }

                    if (hasWrites) {
                        batch.commit().addOnFailureListener { err ->
                            lastDeliveryAckSignature.remove(chatId)
                            Log.w(TAG, "Global delivery ack batch failed for $chatId: ${err.message}")
                        }
                    }
                } catch (e: Exception) {
                    lastDeliveryAckSignature.remove(chatId)
                    Log.w(TAG, "Global delivery ack error for $chatId: ${e.message}")
                }
            }
            .addOnFailureListener { err ->
                lastDeliveryAckSignature.remove(chatId)
                Log.w(TAG, "Global delivery ack query failed for $chatId: ${err.message}")
            }
    }

    private fun startLudoInvitesWatcher(myUid: String) {
        val db = runCatching { FirebaseProvider.rtdb() }.getOrNull() ?: return
        val ref = db.getReference("ludoInvites").child(myUid)
        val listener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                val inviteId = snapshot.key?.trim().orEmpty()
                if (inviteId.isBlank() || !seenInviteIds.add(inviteId)) return
                val roomCode = (snapshot.child("roomCode").value as? String)?.trim()?.uppercase().orEmpty()
                if (roomCode.isBlank()) return
                val fromUid = (snapshot.child("fromUid").value as? String)?.trim().orEmpty()
                if (fromUid == myUid) return
                val ts = (snapshot.child("timestamp").value as? Number)?.toLong() ?: 0L
                val now = System.currentTimeMillis()
                if (ts > 0L && now - ts > STALE_INVITE_MS) return

                val fromName = (snapshot.child("fromName").value as? String)?.trim()
                    ?.takeIf { it.isNotBlank() } ?: "A friend"
                val mode = (snapshot.child("mode").value as? String)?.trim().orEmpty()
                val modeLabel = if (mode.equals("quick", ignoreCase = true)) {
                    "Quick Mode"
                } else {
                    "Classic Mode"
                }

                AppNotificationManager.showLudoRoomNotification(
                    roomCode = roomCode,
                    title = "$fromName invited you to Ludo",
                    body = "Jump straight into room #$roomCode ($modeLabel)",
                    modeLabel = modeLabel,
                    isJoinAlert = false
                )
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onChildRemoved(snapshot: DataSnapshot) = Unit
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Ludo invites listener cancelled: ${error.message}")
            }
        }
        ref.addChildEventListener(listener)
        invitesRef = ref
        invitesListener = listener
    }

    private fun startSnakesInvitesWatcher(myUid: String) {
        val db = runCatching { FirebaseProvider.rtdb() }.getOrNull() ?: return
        val ref = db.getReference("snakesInvites").child(myUid)
        val listener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                val inviteId = snapshot.key?.trim().orEmpty()
                if (inviteId.isBlank() || !seenSnakesInviteIds.add(inviteId)) return
                val roomCode = (snapshot.child("roomCode").value as? String)?.trim()?.uppercase().orEmpty()
                if (roomCode.isBlank()) return
                val fromUid = (snapshot.child("fromUid").value as? String)?.trim().orEmpty()
                if (fromUid == myUid) return
                val ts = (snapshot.child("timestamp").value as? Number)?.toLong() ?: 0L
                val now = System.currentTimeMillis()
                if (ts > 0L && now - ts > STALE_INVITE_MS) return

                val fromName = (snapshot.child("fromName").value as? String)?.trim()
                    ?.takeIf { it.isNotBlank() } ?: "A friend"
                val mode = (snapshot.child("mode").value as? String)?.trim().orEmpty()
                val modeLabel = if (mode.equals("RIVAL_CHAOS", ignoreCase = true)) {
                    "Rival Chaos"
                } else {
                    "Classic"
                }

                AppNotificationManager.showSnakesRoomNotification(
                    roomCode = roomCode,
                    title = "🐍 Snakes & Ladders Invite from $fromName",
                    body = "Jump straight into room #$roomCode ($modeLabel)"
                )
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onChildRemoved(snapshot: DataSnapshot) = Unit
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Snakes invites listener cancelled: ${error.message}")
            }
        }
        ref.addChildEventListener(listener)
        snakesInvitesRef = ref
        snakesInvitesListener = listener
    }

    private fun startChessInvitesWatcher(myUid: String) {
        val db = runCatching { FirebaseProvider.rtdb() }.getOrNull() ?: return
        val ref = db.getReference("chessInvites").child(myUid)
        val listener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                val inviteId = snapshot.key?.trim().orEmpty()
                if (inviteId.isBlank() || !seenChessInviteIds.add(inviteId)) return
                val roomCode = (snapshot.child("roomCode").value as? String)?.trim()?.uppercase().orEmpty()
                if (roomCode.isBlank()) return
                val fromUid = (snapshot.child("fromUid").value as? String)?.trim().orEmpty()
                if (fromUid == myUid) return
                val ts = (snapshot.child("timestamp").value as? Number)?.toLong() ?: 0L
                val now = System.currentTimeMillis()
                if (ts > 0L && now - ts > STALE_INVITE_MS) return

                val fromName = (snapshot.child("fromName").value as? String)?.trim()
                    ?.takeIf { it.isNotBlank() } ?: "A friend"
                val tcRaw = (snapshot.child("timeControl").value as? String)?.trim().orEmpty()
                val tcLabel = com.example.chess.ChessTimeControl.fromWire(tcRaw).label

                AppNotificationManager.showChessRoomNotification(
                    roomCode = roomCode,
                    title = "♟️ Chess Invite from $fromName",
                    body = "Jump straight into room #$roomCode ($tcLabel)"
                )
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onChildRemoved(snapshot: DataSnapshot) = Unit
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Chess invites listener cancelled: ${error.message}")
            }
        }
        ref.addChildEventListener(listener)
        chessInvitesRef = ref
        chessInvitesListener = listener
    }

    private fun startDotsInvitesWatcher(myUid: String) {
        val db = runCatching { FirebaseProvider.rtdb() }.getOrNull() ?: return
        val ref = db.getReference("dotsInvites").child(myUid)
        val listener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                val inviteId = snapshot.key?.trim().orEmpty()
                if (inviteId.isBlank() || !seenDotsInviteIds.add(inviteId)) return
                val roomCode = (snapshot.child("roomCode").value as? String)?.trim()?.uppercase().orEmpty()
                if (roomCode.isBlank()) return
                val fromUid = (snapshot.child("fromUid").value as? String)?.trim().orEmpty()
                if (fromUid == myUid) return
                val ts = (snapshot.child("timestamp").value as? Number)?.toLong() ?: 0L
                val now = System.currentTimeMillis()
                if (ts > 0L && now - ts > STALE_INVITE_MS) return

                val fromName = (snapshot.child("fromName").value as? String)?.trim()
                    ?.takeIf { it.isNotBlank() } ?: "A friend"
                val gameType = (snapshot.child("gameType").value as? String)?.trim()?.uppercase().orEmpty()
                if (gameType == "STRIKE") {
                    val stadiumRaw = (snapshot.child("stadium").value as? String)?.trim().orEmpty()
                    val stadiumLabel = com.example.strikepitch.StrikePitchStadium.fromWire(stadiumRaw).label
                    AppNotificationManager.showStrikePitchRoomNotification(
                        roomCode = roomCode,
                        title = "⚽ Strike Pitch Invite from $fromName",
                        body = "Jump straight into room #$roomCode ($stadiumLabel)"
                    )
                } else if (gameType == "TICTACTOE") {
                    val boardSize = ((snapshot.child("boardSize").value as? Number)?.toInt() ?: 3).let {
                        if (it == 5) 5 else 3
                    }
                    val totalRounds = ((snapshot.child("totalRounds").value as? Number)?.toInt() ?: 10).coerceAtLeast(1)
                    AppNotificationManager.showTicTacToeRoomNotification(
                        roomCode = roomCode,
                        title = "✕○ Tic Tac Toe Invite from $fromName",
                        body = "Jump straight into room #$roomCode (${boardSize}×${boardSize} · Set of $totalRounds)"
                    )
                } else {
                    val gridRaw = (snapshot.child("gridSize").value as? String)?.trim().orEmpty()
                    val gridLabel = com.example.dots.DotsGridSize.fromWire(gridRaw).label

                    AppNotificationManager.showDotsRoomNotification(
                        roomCode = roomCode,
                        title = "✏️ Dots & Boxes Invite from $fromName",
                        body = "Jump straight into room #$roomCode ($gridLabel)"
                    )
                }
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onChildRemoved(snapshot: DataSnapshot) = Unit
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Dots invites listener cancelled: ${error.message}")
            }
        }
        ref.addChildEventListener(listener)
        dotsInvitesRef = ref
        dotsInvitesListener = listener
    }
}
