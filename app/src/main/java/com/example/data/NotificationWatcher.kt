package com.example.data

import android.content.Context
import android.util.Log
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.firestore.ListenerRegistration
import java.util.concurrent.ConcurrentHashMap

/**
 * App-scoped real-time listener that watches:
 * 1. Firestore `chats` where `participantIds` contains `myUid` -> fires heads-up message notifications.
 * 2. RTDB `ludoInvites/{myUid}` -> fires heads-up Ludo room invite notifications.
 * 3. RTDB `ludoRooms/{hostedRoomCode}/players` -> notifies host when a friend joins their waiting room.
 */
object NotificationWatcher {
    private const val TAG = "NotificationWatcher"
    private const val STALE_INVITE_MS = 120_000L

    @Volatile
    private var activeUid: String? = null

    private var chatsRegistration: ListenerRegistration? = null
    private var chatsHydrated = false
    private val lastNotifiedChatTs = ConcurrentHashMap<String, Long>()

    private var invitesRef: DatabaseReference? = null
    private var invitesListener: ChildEventListener? = null
    private val seenInviteIds = ConcurrentHashMap.newKeySet<String>()

    private var hostedRoomCode: String? = null
    private var hostedPlayersRef: DatabaseReference? = null
    private var hostedPlayersListener: ChildEventListener? = null
    private val seenHostedPlayerUids = ConcurrentHashMap.newKeySet<String>()

    @Synchronized
    fun start(context: Context, uid: String) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return
        AppNotificationManager.init(context)
        if (activeUid == cleanUid && chatsRegistration != null && invitesListener != null) {
            return
        }
        stop()
        activeUid = cleanUid
        startChatsWatcher(cleanUid)
        startLudoInvitesWatcher(cleanUid)
    }

    @Synchronized
    fun stop() {
        chatsRegistration?.remove()
        chatsRegistration = null
        chatsHydrated = false
        lastNotifiedChatTs.clear()

        val invRef = invitesRef
        val invListener = invitesListener
        if (invRef != null && invListener != null) {
            runCatching { invRef.removeEventListener(invListener) }
        }
        invitesRef = null
        invitesListener = null
        seenInviteIds.clear()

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

    private fun startChatsWatcher(myUid: String) {
        val db = FirebaseProvider.getFirestore().getOrNull() ?: return
        chatsHydrated = false
        lastNotifiedChatTs.clear()

        chatsRegistration = db.collection("chats")
            .whereArrayContains("participantIds", myUid)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    if (error != null) Log.w(TAG, "Chats notification listener error: ${error.message}")
                    return@addSnapshotListener
                }
                if (!chatsHydrated) {
                    chatsHydrated = true
                    snapshot.documents.forEach { doc ->
                        val ts = doc.getTimestamp("lastMessageAt")?.toDate()?.time
                            ?: doc.getTimestamp("lastMessageTime")?.toDate()?.time
                            ?: doc.getLong("lastMessageTimestampMs")
                            ?: 0L
                        lastNotifiedChatTs[doc.id] = ts
                    }
                    return@addSnapshotListener
                }

                snapshot.documentChanges.forEach { change ->
                    val doc = change.document
                    val chatId = doc.id
                    val senderId = doc.getString("lastMessageSenderId").orEmpty()
                    val msgTs = doc.getTimestamp("lastMessageAt")?.toDate()?.time
                        ?: doc.getTimestamp("lastMessageTime")?.toDate()?.time
                        ?: doc.getLong("lastMessageTimestampMs")
                        ?: System.currentTimeMillis()
                    val prevTs = lastNotifiedChatTs[chatId] ?: 0L
                    if (msgTs <= prevTs) return@forEach
                    lastNotifiedChatTs[chatId] = msgTs

                    if (doc.getBoolean("deletedForEveryone") == true) return@forEach
                    val mutedList = (doc.get("mutedBy") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                    if (myUid in mutedList) return@forEach

                    if (senderId.isBlank() || senderId == myUid || senderId == ChatSchemaConstants.SYSTEM_SENDER_ID) return@forEach

                    val preview = doc.getString("lastMessageText")?.trim()
                        ?.takeIf { it.isNotBlank() }
                        ?: "New message"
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
                        chatId = chatId,
                        senderName = senderDisplay,
                        previewText = preview,
                        senderUid = senderId,
                        senderPhotoUrl = senderPhotoUrl,
                        isGroup = isGroup,
                        groupName = groupName,
                        timestampMs = msgTs
                    )
                }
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
}
