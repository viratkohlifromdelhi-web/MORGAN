package com.example.call

import android.content.Context
import android.util.Log
import com.example.data.AppNotificationManager
import com.example.data.ChatLockManager
import com.example.data.ChatRepository
import com.example.data.FirebaseProvider
import com.example.data.PushDispatcher
import com.example.data.VoiceCallManager
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.UUID

enum class DmCallStatus {
    IDLE,
    RINGING,
    ACCEPTED,
    DECLINED,
    MISSED,
    BUSY,
    ENDED;

    val isTerminal: Boolean
        get() = this == DECLINED || this == MISSED || this == BUSY || this == ENDED

    companion object {
        fun fromWire(raw: String?): DmCallStatus =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: IDLE
    }
}

data class DmCallSession(
    val callId: String = "",
    val chatId: String = "",
    val callerUid: String = "",
    val callerName: String = "",
    val callerPhotoUrl: String = "",
    val calleeUid: String = "",
    val calleeName: String = "",
    val calleePhotoUrl: String = "",
    val callType: String = "video", // "video" | "voice"
    val status: DmCallStatus = DmCallStatus.IDLE,
    val createdAtMs: Long = 0L,
    val answeredAtMs: Long = 0L,
    val endedAtMs: Long = 0L,
    val isLockedChat: Boolean = false
) {
    val isVideoCall: Boolean
        get() = callType.equals("video", ignoreCase = true)

    fun isIncomingFor(myUid: String): Boolean =
        myUid.isNotBlank() && calleeUid == myUid && status == DmCallStatus.RINGING

    fun peerUid(myUid: String): String =
        if (myUid == callerUid) calleeUid else callerUid

    fun peerName(myUid: String): String =
        if (myUid == callerUid) calleeName.ifBlank { "Friend" } else callerName.ifBlank { "Friend" }

    fun peerPhotoUrl(myUid: String): String =
        if (myUid == callerUid) calleePhotoUrl else callerPhotoUrl
}

/**
 * Pure Kotlin signaling state rules so unit tests can verify every transition and timeout cleanly.
 */
object DmCallStateRules {
    const val RING_TIMEOUT_MS = 35_000L

    fun isRingTimedOut(createdAtMs: Long, serverNowMs: Long): Boolean {
        if (createdAtMs <= 0L) return false
        return (serverNowMs - createdAtMs) >= RING_TIMEOUT_MS
    }

    fun canTransition(from: DmCallStatus, to: DmCallStatus): Boolean = when (from) {
        DmCallStatus.IDLE -> to == DmCallStatus.RINGING
        DmCallStatus.RINGING -> to in setOf(
            DmCallStatus.ACCEPTED,
            DmCallStatus.DECLINED,
            DmCallStatus.MISSED,
            DmCallStatus.BUSY,
            DmCallStatus.ENDED
        )
        DmCallStatus.ACCEPTED -> to == DmCallStatus.ENDED
        DmCallStatus.DECLINED, DmCallStatus.MISSED, DmCallStatus.BUSY, DmCallStatus.ENDED -> false
    }
}

/**
 * Process-wide 1-on-1 DM Call signaling repository over Firebase RTDB `calls/{callId}`.
 *
 * - Uses `.info/serverTimeOffset` for accurate 35s ring timeouts even with skewed device clocks.
 * - Guards against double-calls with `BUSY` when a user is already in an active call.
 * - Cleans up stale ringing nodes automatically via `onDisconnect()`.
 * - Dispatches high-priority `send-push` notifications (`incoming_call`), masked if chat is locked.
 * - Writes an idempotent `CALL_EVENT` timeline bubble via [ChatRepository.sendCallEventMessage].
 */
object CallSignalingRepository {
    private const val TAG = "CallSignalingRepo"
    private const val CALLS_ROOT = "calls"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _incomingCall = MutableStateFlow<DmCallSession?>(null)
    val incomingCall: StateFlow<DmCallSession?> = _incomingCall.asStateFlow()

    private val _activeCall = MutableStateFlow<DmCallSession?>(null)
    val activeCall: StateFlow<DmCallSession?> = _activeCall.asStateFlow()

    private val _isMinimized = MutableStateFlow(false)
    val isMinimized: StateFlow<Boolean> = _isMinimized.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var observedUid: String? = null

    @Volatile
    private var serverTimeOffsetMs: Long = 0L

    private var callsListenerRef: DatabaseReference? = null
    private var callsListener: ValueEventListener? = null
    private var activeCallRef: DatabaseReference? = null
    private var activeCallListener: ValueEventListener? = null
    private var serverOffsetRef: DatabaseReference? = null
    private var serverOffsetListener: ValueEventListener? = null
    private var ringTimeoutJob: Job? = null

    fun setMinimized(minimized: Boolean) {
        _isMinimized.value = minimized
    }

    fun startObserving(context: Context, myUid: String?) {
        val cleanUid = myUid?.trim().orEmpty()
        appContext = context.applicationContext
        if (cleanUid.isBlank()) {
            stopObserving()
            return
        }
        if (observedUid == cleanUid && callsListener != null) return
        stopObserving()
        observedUid = cleanUid

        runCatching {
            val rtdb = FirebaseProvider.rtdb()
            val offsetRef = rtdb.getReference(".info/serverTimeOffset")
            serverOffsetRef = offsetRef
            val offsetListener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    serverTimeOffsetMs = snapshot.getValue(Long::class.java) ?: 0L
                }
                override fun onCancelled(error: DatabaseError) {}
            }
            serverOffsetListener = offsetListener
            offsetRef.addValueEventListener(offsetListener)

            val ref = rtdb.getReference(CALLS_ROOT)
            callsListenerRef = ref
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val now = System.currentTimeMillis() + serverTimeOffsetMs
                    var foundIncoming: DmCallSession? = null
                    for (child in snapshot.children) {
                        val session = child.toDmCallSession() ?: continue
                        if (!session.isIncomingFor(cleanUid)) continue
                        if (DmCallStateRules.isRingTimedOut(session.createdAtMs, now)) continue
                        val locked = appContext?.let {
                            ChatLockManager.isChatLockedLocally(it, cleanUid, session.chatId)
                        } == true
                        val hydrated = session.copy(isLockedChat = locked)
                        // Busy guard: auto-decline secondary incoming calls if already on a call
                        val current = _activeCall.value
                        if (current != null && !current.status.isTerminal && current.callId != hydrated.callId) {
                            scope.launch { markCallStatus(hydrated.callId, DmCallStatus.BUSY) }
                            continue
                        }
                        foundIncoming = hydrated
                        break
                    }
                    val prevIncoming = _incomingCall.value
                    _incomingCall.value = foundIncoming
                    if (prevIncoming != null && foundIncoming == null) {
                        AppNotificationManager.cancelIncomingCallNotification(prevIncoming.callId)
                    }
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "calls observer cancelled: ${error.message}")
                }
            }
            callsListener = listener
            ref.orderByChild("calleeUid").equalTo(cleanUid).addValueEventListener(listener)
        }
    }

    fun stopObserving() {
        callsListener?.let { listener ->
            runCatching { callsListenerRef?.removeEventListener(listener) }
        }
        callsListener = null
        callsListenerRef = null
        serverOffsetListener?.let { listener ->
            runCatching { serverOffsetRef?.removeEventListener(listener) }
        }
        serverOffsetListener = null
        serverOffsetRef = null
        detachActiveCallListener()
        ringTimeoutJob?.cancel()
        ringTimeoutJob = null
        observedUid = null
        _incomingCall.value = null
    }

    suspend fun startOutgoingCall(
        context: Context,
        chatId: String,
        callerUid: String,
        callerName: String,
        callerPhotoUrl: String,
        calleeUid: String,
        calleeName: String,
        calleePhotoUrl: String,
        isVideo: Boolean
    ): Result<DmCallSession> {
        val current = _activeCall.value
        if (current != null && !current.status.isTerminal) {
            return Result.failure(IllegalStateException("Already in a call."))
        }
        val callId = "c_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
        val nowMs = System.currentTimeMillis() + serverTimeOffsetMs
        val isLocked = ChatLockManager.isChatLockedLocally(context, callerUid, chatId)
        val session = DmCallSession(
            callId = callId,
            chatId = chatId,
            callerUid = callerUid,
            callerName = callerName,
            callerPhotoUrl = callerPhotoUrl,
            calleeUid = calleeUid,
            calleeName = calleeName,
            calleePhotoUrl = calleePhotoUrl,
            callType = if (isVideo) "video" else "voice",
            status = DmCallStatus.RINGING,
            createdAtMs = nowMs,
            isLockedChat = isLocked
        )
        return try {
            val ref = FirebaseProvider.rtdb().getReference(CALLS_ROOT).child(callId)
            ref.onDisconnect().updateChildren(mapOf("status" to DmCallStatus.ENDED.name, "endedAtMs" to ServerValue.TIMESTAMP))
            ref.setValue(
                mapOf(
                    "callId" to callId,
                    "chatId" to chatId,
                    "callerUid" to callerUid,
                    "callerName" to callerName,
                    "callerPhotoUrl" to callerPhotoUrl,
                    "calleeUid" to calleeUid,
                    "calleeName" to calleeName,
                    "calleePhotoUrl" to calleePhotoUrl,
                    "callType" to session.callType,
                    "status" to DmCallStatus.RINGING.name,
                    "createdAtMs" to ServerValue.TIMESTAMP
                )
            ).await()

            _activeCall.value = session
            _isMinimized.value = false
            attachActiveCallListener(callId, myUid = callerUid)
            startRingTimeout(session)

            VoiceCallManager.joinDmCallChannel(
                callId = callId,
                peerName = calleeName,
                firebaseUid = callerUid,
                displayName = callerName,
                startWithVideo = isVideo
            )
            com.example.data.CallForegroundService.startOrUpdate(
                context = context,
                peerName = if (isLocked) "Locked chat" else calleeName,
                isVideo = isVideo
            )
            PushDispatcher.notifyIncomingCall(
                callerUid = callerUid,
                callerName = callerName,
                callerPhotoUrl = callerPhotoUrl,
                calleeUid = calleeUid,
                callId = callId,
                chatId = chatId,
                callType = session.callType,
                isLocked = isLocked
            )
            Result.success(session)
        } catch (e: Exception) {
            Log.e(TAG, "startOutgoingCall failed", e)
            Result.failure(e)
        }
    }

    fun acceptIncomingCall(
        context: Context,
        session: DmCallSession,
        myUid: String,
        myName: String,
        withVideo: Boolean,
        startMuted: Boolean = false
    ) {
        AppNotificationManager.cancelIncomingCallNotification(session.callId)
        _incomingCall.value = null
        val accepted = session.copy(
            status = DmCallStatus.ACCEPTED,
            answeredAtMs = System.currentTimeMillis() + serverTimeOffsetMs,
            callType = if (withVideo) "video" else "voice"
        )
        _activeCall.value = accepted
        _isMinimized.value = false
        attachActiveCallListener(session.callId, myUid = myUid)

        scope.launch {
            runCatching {
                FirebaseProvider.rtdb().getReference(CALLS_ROOT).child(session.callId).updateChildren(
                    mapOf(
                        "status" to DmCallStatus.ACCEPTED.name,
                        "answeredAtMs" to ServerValue.TIMESTAMP
                    )
                ).await()
            }
        }
        VoiceCallManager.joinDmCallChannel(
            callId = session.callId,
            peerName = session.peerName(myUid),
            firebaseUid = myUid,
            displayName = myName,
            startWithVideo = withVideo,
            startMuted = startMuted
        )
        com.example.data.CallForegroundService.startOrUpdate(
            context = context,
            peerName = if (session.isLockedChat) "Locked chat" else session.peerName(myUid),
            isVideo = withVideo
        )
    }

    fun declineIncomingCall(session: DmCallSession) {
        AppNotificationManager.cancelIncomingCallNotification(session.callId)
        _incomingCall.value = null
        scope.launch {
            markCallStatus(session.callId, DmCallStatus.DECLINED)
            writeCallEvent(session, DmCallStatus.DECLINED, durationMs = 0L)
        }
    }

    fun endActiveCall(context: Context? = appContext) {
        ringTimeoutJob?.cancel()
        ringTimeoutJob = null
        val current = _activeCall.value
        detachActiveCallListener()
        _activeCall.value = null
        _isMinimized.value = false
        VoiceCallManager.leaveChannel()
        context?.let { com.example.data.CallForegroundService.stop(it) }
        if (current != null) {
            AppNotificationManager.cancelIncomingCallNotification(current.callId)
            val nowMs = System.currentTimeMillis() + serverTimeOffsetMs
            val finalStatus = if (current.status == DmCallStatus.RINGING) DmCallStatus.MISSED else DmCallStatus.ENDED
            val durationMs = if (current.answeredAtMs > 0L) (nowMs - current.answeredAtMs).coerceAtLeast(0L) else 0L
            scope.launch {
                markCallStatus(current.callId, finalStatus)
                writeCallEvent(current, finalStatus, durationMs)
            }
        }
    }

    private fun startRingTimeout(session: DmCallSession) {
        ringTimeoutJob?.cancel()
        ringTimeoutJob = scope.launch {
            delay(DmCallStateRules.RING_TIMEOUT_MS)
            val latest = _activeCall.value
            if (latest != null && latest.callId == session.callId && latest.status == DmCallStatus.RINGING) {
                endActiveCall(appContext)
            }
        }
    }

    private fun attachActiveCallListener(callId: String, myUid: String) {
        detachActiveCallListener()
        runCatching {
            val ref = FirebaseProvider.rtdb().getReference(CALLS_ROOT).child(callId)
            activeCallRef = ref
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val session = snapshot.toDmCallSession() ?: return
                    val current = _activeCall.value
                    if (current?.callId != callId) return
                    val locked = appContext?.let {
                        ChatLockManager.isChatLockedLocally(it, myUid, session.chatId)
                    } == true
                    val updated = session.copy(isLockedChat = locked)
                    if (updated.status.isTerminal) {
                        ringTimeoutJob?.cancel()
                        detachActiveCallListener()
                        _activeCall.value = null
                        _isMinimized.value = false
                        VoiceCallManager.leaveChannel()
                        appContext?.let { com.example.data.CallForegroundService.stop(it) }
                        val durMs = if (updated.answeredAtMs > 0L && updated.endedAtMs > updated.answeredAtMs) {
                            updated.endedAtMs - updated.answeredAtMs
                        } else 0L
                        scope.launch { writeCallEvent(updated, updated.status, durMs) }
                    } else {
                        if (updated.status == DmCallStatus.ACCEPTED) {
                            ringTimeoutJob?.cancel()
                        }
                        _activeCall.value = updated
                    }
                }

                override fun onCancelled(error: DatabaseError) {}
            }
            activeCallListener = listener
            ref.addValueEventListener(listener)
        }
    }

    private fun detachActiveCallListener() {
        activeCallListener?.let { listener ->
            runCatching { activeCallRef?.removeEventListener(listener) }
        }
        activeCallListener = null
        activeCallRef = null
    }

    private suspend fun markCallStatus(callId: String, status: DmCallStatus) {
        runCatching {
            val ref = FirebaseProvider.rtdb().getReference(CALLS_ROOT).child(callId)
            ref.onDisconnect().cancel()
            ref.updateChildren(
                mapOf(
                    "status" to status.name,
                    "endedAtMs" to ServerValue.TIMESTAMP
                )
            ).await()
        }
    }

    private suspend fun writeCallEvent(session: DmCallSession, status: DmCallStatus, durationMs: Long) {
        val ctx = appContext ?: return
        runCatching {
            ChatRepository(ctx).sendCallEventMessage(
                chatId = session.chatId,
                callId = session.callId,
                callerUid = session.callerUid,
                callerName = session.callerName,
                calleeUid = session.calleeUid,
                callType = session.callType,
                callState = status.name,
                durationMs = durationMs
            )
        }
    }

    private fun DataSnapshot.toDmCallSession(): DmCallSession? {
        val callId = child("callId").getValue(String::class.java)?.trim().orEmpty().ifBlank { key.orEmpty() }
        if (callId.isBlank()) return null
        return DmCallSession(
            callId = callId,
            chatId = child("chatId").getValue(String::class.java).orEmpty(),
            callerUid = child("callerUid").getValue(String::class.java).orEmpty(),
            callerName = child("callerName").getValue(String::class.java).orEmpty(),
            callerPhotoUrl = child("callerPhotoUrl").getValue(String::class.java).orEmpty(),
            calleeUid = child("calleeUid").getValue(String::class.java).orEmpty(),
            calleeName = child("calleeName").getValue(String::class.java).orEmpty(),
            calleePhotoUrl = child("calleePhotoUrl").getValue(String::class.java).orEmpty(),
            callType = child("callType").getValue(String::class.java).orEmpty().ifBlank { "voice" },
            status = DmCallStatus.fromWire(child("status").getValue(String::class.java)),
            createdAtMs = child("createdAtMs").getValue(Long::class.java) ?: 0L,
            answeredAtMs = child("answeredAtMs").getValue(Long::class.java) ?: 0L,
            endedAtMs = child("endedAtMs").getValue(Long::class.java) ?: 0L
        )
    }
}
