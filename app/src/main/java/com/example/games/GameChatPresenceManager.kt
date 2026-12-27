package com.example.games

import android.util.Log
import com.example.data.FirebaseProvider
import com.example.ui.components.DockedTypingMember
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ChatPresenceMember(
    val uid: String,
    val displayName: String,
    val colorHex: String = "",
    val inChat: Boolean = false,
    val isTyping: Boolean = false,
    val updatedAt: Long = 0L,
    val photoUrl: String = ""
)

data class GameChatPresenceSnapshot(
    val members: List<ChatPresenceMember> = emptyList(),
    val inChatMembers: List<ChatPresenceMember> = emptyList(),
    val typingMembers: List<ChatPresenceMember> = emptyList()
) {
    val inChatCount: Int get() = inChatMembers.size
    val isAnyoneTyping: Boolean get() = typingMembers.isNotEmpty()

    fun isMemberInChat(uid: String): Boolean =
        uid.isNotBlank() && inChatMembers.any { it.uid == uid }

    fun isMemberTyping(uid: String): Boolean =
        uid.isNotBlank() && typingMembers.any { it.uid == uid }

    fun toDockedTypingMembers(): List<DockedTypingMember> =
        typingMembers.map {
            DockedTypingMember(
                id = it.uid,
                name = it.displayName,
                photoUrl = it.photoUrl
            )
        }
}

/**
 * Shared Firebase RTDB live presence manager for in-game Room Chat across all 5 games.
 *
 * Writes to `{roomRoot}/{roomKey}/chatPresence/{uid}` with `ServerValue.TIMESTAMP`,
 * attaches `onDisconnect().removeValue()`, debounces `isTyping` by `2_800ms`, and filters
 * out stale entries older than `12_000ms` using `.info/serverTimeOffset`.
 */
class GameChatPresenceManager(
    private val roomRoot: String,
    private val roomKey: String,
    private val selfUid: String,
    selfDisplayName: String,
    selfColorHex: String = "",
    selfPhotoUrl: String = "",
    private val scope: CoroutineScope
) {
    companion object {
        private const val TAG = "GameChatPresence"
        const val TYPING_DEBOUNCE_MS = 3_000L
        const val STALE_TIMEOUT_MS = 18_000L
        private const val HEARTBEAT_INTERVAL_MS = 5_000L
        private const val SWEEP_INTERVAL_MS = 3_000L
    }

    private var selfDisplayName: String = selfDisplayName.trim().ifBlank { "Player" }
    private var selfColorHex: String = selfColorHex.trim()
    private var selfPhotoUrl: String = selfPhotoUrl.trim()

    @Volatile
    private var serverOffsetMs: Long = 0L

    @Volatile
    private var currentInChat: Boolean = false

    @Volatile
    private var currentIsTyping: Boolean = false

    @Volatile
    private var started: Boolean = false

    @Volatile
    private var lastRawMembers: Map<String, ChatPresenceMember> = emptyMap()

    private val _snapshot = MutableStateFlow(GameChatPresenceSnapshot())
    val snapshot: StateFlow<GameChatPresenceSnapshot> = _snapshot.asStateFlow()

    private var presenceRef: DatabaseReference? = null
    private var selfRef: DatabaseReference? = null
    private var offsetRef: DatabaseReference? = null
    private var presenceListener: ValueEventListener? = null
    private var offsetListener: ValueEventListener? = null
    private var typingTimeoutJob: Job? = null
    private var heartbeatJob: Job? = null
    private var sweepJob: Job? = null

    fun updateSelfProfile(displayName: String, colorHex: String, photoUrl: String = selfPhotoUrl) {
        val cleanName = displayName.trim().ifBlank { "Player" }
        val cleanColor = colorHex.trim()
        val cleanPhoto = photoUrl.trim()
        val changed = cleanName != selfDisplayName || cleanColor != selfColorHex || cleanPhoto != selfPhotoUrl
        selfDisplayName = cleanName
        selfColorHex = cleanColor
        selfPhotoUrl = cleanPhoto
        if (changed && started && (currentInChat || currentIsTyping)) {
            writeSelfState(currentInChat, currentIsTyping)
        }
    }

    fun start() {
        if (started || roomRoot.isBlank() || roomKey.isBlank() || selfUid.isBlank()) return
        val db = FirebaseProvider.getRealtimeDatabase().getOrNull() ?: return
        started = true

        val pRef = db.getReference(roomRoot).child(roomKey).child("chatPresence")
        val sRef = pRef.child(selfUid)
        val oRef = db.getReference(".info/serverTimeOffset")

        presenceRef = pRef
        selfRef = sRef
        offsetRef = oRef

        val oListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val offset = when (val raw = snapshot.value) {
                    is Number -> raw.toLong()
                    is String -> raw.toLongOrNull() ?: 0L
                    else -> 0L
                }
                serverOffsetMs = offset
                publishFiltered()
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "serverTimeOffset cancelled: ${error.message}")
            }
        }
        offsetListener = oListener
        oRef.addValueEventListener(oListener)

        val pListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val parsed = linkedMapOf<String, ChatPresenceMember>()
                for (child in snapshot.children) {
                    val uid = child.key?.trim().orEmpty()
                    if (uid.isEmpty()) continue
                    val inChat = child.child("inChat").getValue(Boolean::class.java) ?: false
                    val isTyping = child.child("isTyping").getValue(Boolean::class.java) ?: false
                    val displayName = child.child("displayName").getValue(String::class.java)
                        ?.trim()
                        ?.takeIf { it.isNotBlank() }
                        ?: "Player"
                    val colorHex = child.child("color").getValue(String::class.java)
                        ?.trim()
                        .orEmpty()
                    val photoUrl = child.child("photoUrl").getValue(String::class.java)
                        ?.trim()
                        .orEmpty()
                    val updatedAt = when (val raw = child.child("updatedAt").value) {
                        is Number -> raw.toLong()
                        is String -> raw.toLongOrNull() ?: 0L
                        else -> 0L
                    }
                    parsed[uid] = ChatPresenceMember(
                        uid = uid,
                        displayName = displayName,
                        colorHex = colorHex,
                        inChat = inChat,
                        isTyping = isTyping,
                        updatedAt = updatedAt,
                        photoUrl = photoUrl
                    )
                }
                lastRawMembers = parsed
                publishFiltered()
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "chatPresence cancelled for $roomRoot/$roomKey: ${error.message}")
            }
        }
        presenceListener = pListener
        pRef.addValueEventListener(pListener)

        sweepJob?.cancel()
        sweepJob = scope.launch {
            while (isActive) {
                delay(SWEEP_INTERVAL_MS)
                publishFiltered()
            }
        }
    }

    fun setInChat(inChat: Boolean) {
        if (!started) start()
        if (currentInChat == inChat && !(!inChat && currentIsTyping)) return
        currentInChat = inChat
        if (!inChat) {
            typingTimeoutJob?.cancel()
            typingTimeoutJob = null
            currentIsTyping = false
            heartbeatJob?.cancel()
            heartbeatJob = null
            writeSelfState(inChat = false, isTyping = false)
        } else {
            runCatching { selfRef?.onDisconnect()?.removeValue() }
            writeSelfState(inChat = true, isTyping = currentIsTyping)
            startHeartbeat()
        }
    }

    fun onDraftChanged(text: String) {
        if (!started) start()
        if (text.isBlank()) {
            clearTyping()
            return
        }
        if (!currentIsTyping) {
            currentIsTyping = true
            runCatching { selfRef?.onDisconnect()?.removeValue() }
            writeSelfState(inChat = currentInChat, isTyping = true)
            startHeartbeat()
        }
        typingTimeoutJob?.cancel()
        typingTimeoutJob = scope.launch {
            delay(TYPING_DEBOUNCE_MS)
            if (currentIsTyping) {
                currentIsTyping = false
                writeSelfState(inChat = currentInChat, isTyping = false)
                if (!currentInChat) {
                    heartbeatJob?.cancel()
                    heartbeatJob = null
                }
            }
        }
    }

    fun clearTyping() {
        typingTimeoutJob?.cancel()
        typingTimeoutJob = null
        if (!currentIsTyping) return
        currentIsTyping = false
        if (started) {
            writeSelfState(inChat = currentInChat, isTyping = false)
        }
        if (!currentInChat) {
            heartbeatJob?.cancel()
            heartbeatJob = null
        }
    }

    fun leave() {
        typingTimeoutJob?.cancel()
        typingTimeoutJob = null
        heartbeatJob?.cancel()
        heartbeatJob = null
        sweepJob?.cancel()
        sweepJob = null
        currentInChat = false
        currentIsTyping = false

        val sRef = selfRef
        if (sRef != null) {
            runCatching { sRef.onDisconnect().cancel() }
            runCatching { sRef.removeValue() }
        }
        presenceListener?.let { listener ->
            runCatching { presenceRef?.removeEventListener(listener) }
        }
        offsetListener?.let { listener ->
            runCatching { offsetRef?.removeEventListener(listener) }
        }
        presenceListener = null
        offsetListener = null
        presenceRef = null
        selfRef = null
        offsetRef = null
        lastRawMembers = emptyMap()
        started = false
        _snapshot.value = GameChatPresenceSnapshot()
    }

    private fun startHeartbeat() {
        if (heartbeatJob?.isActive == true) return
        heartbeatJob = scope.launch {
            while (isActive && (currentInChat || currentIsTyping)) {
                delay(HEARTBEAT_INTERVAL_MS)
                if (currentInChat || currentIsTyping) {
                    writeSelfState(inChat = currentInChat, isTyping = currentIsTyping)
                }
            }
        }
    }

    private fun writeSelfState(inChat: Boolean, isTyping: Boolean) {
        val ref = selfRef ?: return
        if (!inChat && !isTyping) {
            runCatching { ref.removeValue() }
            return
        }
        val payload = hashMapOf<String, Any>(
            "inChat" to inChat,
            "isTyping" to isTyping,
            "displayName" to selfDisplayName,
            "color" to selfColorHex,
            "photoUrl" to selfPhotoUrl,
            "updatedAt" to ServerValue.TIMESTAMP
        )
        runCatching {
            ref.onDisconnect().removeValue()
            ref.setValue(payload)
        }.onFailure { err ->
            Log.w(TAG, "Failed to update chatPresence: ${err.message}")
        }
    }

    private fun publishFiltered() {
        val now = System.currentTimeMillis() + serverOffsetMs
        val fresh = lastRawMembers.values.filter { member ->
            if (member.uid == selfUid) return@filter false
            if (!member.inChat && !member.isTyping) return@filter false
            if (member.updatedAt <= 0L) return@filter false
            (now - member.updatedAt) <= STALE_TIMEOUT_MS
        }.sortedBy { it.displayName.lowercase() }

        _snapshot.value = GameChatPresenceSnapshot(
            members = fresh,
            inChatMembers = fresh.filter { it.inChat },
            typingMembers = fresh.filter { it.isTyping }
        )
    }
}
