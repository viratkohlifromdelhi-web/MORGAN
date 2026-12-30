package com.example.data

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local-first, monotone persistent cache for game room lifecycle states.
 *
 * - In-memory [ConcurrentHashMap] gives synchronous zero-latency reads on Frame 0 so returning
 *   to a chat never flashes an already-closed/finished/deleted room invite as "Join".
 * - Persists atomically to `filesDir/morgan_cache/room_state_cache.json` (temp file + `fsync` +
 *   rename) with bounded LRU pruning (max [MAX_ENTRIES] entries).
 * - Enforces monotone finality: once an entry is terminal (`CLOSED`, `FINISHED`, `EXPIRED`,
 *   `CANCELLED`, or `notFound = true`), a non-terminal status (`WAITING`, `PLAYING`, `UNKNOWN`)
 *   NEVER overwrites it.
 */
object RoomStateCache {
    private const val TAG = "RoomStateCache"
    private const val CACHE_DIR_NAME = "morgan_cache"
    private const val CACHE_FILE_NAME = "room_state_cache.json"
    private const val MAX_ENTRIES = 500
    private const val FLUSH_DEBOUNCE_MS = 300L
    const val DEFAULT_MAX_AGE_MS = 30_000L

    enum class CachedRoomStatus { UNKNOWN, WAITING, PLAYING, CLOSED, FINISHED, EXPIRED, CANCELLED }

    data class Entry(
        val gameType: String,
        val roomCode: String,
        val status: CachedRoomStatus,
        val rawStatus: String,
        val isTerminal: Boolean,
        val updatedAtMs: Long,
        val lastVerifiedAtMs: Long,
        val notFound: Boolean = false
    ) {
        val isClosedOrEnded: Boolean
            get() = isTerminal || notFound ||
                status == CachedRoomStatus.CLOSED || status == CachedRoomStatus.FINISHED ||
                status == CachedRoomStatus.EXPIRED || status == CachedRoomStatus.CANCELLED
    }

    private val entries = ConcurrentHashMap<String, Entry>()
    private val ioLock = Any()
    private val initialized = AtomicBoolean(false)

    @Volatile
    private var cacheFile: File? = null

    private val flushExecutor by lazy {
        Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "morgan-room-state-cache").apply { isDaemon = true }
        }
    }

    @Volatile
    private var pendingFlush: ScheduledFuture<*>? = null

    fun init(context: Context) {
        val appCtx = context.applicationContext
        val dir = File(appCtx.filesDir, CACHE_DIR_NAME)
        val file = File(dir, CACHE_FILE_NAME)
        cacheFile = file
        if (initialized.compareAndSet(false, true)) {
            flushExecutor.execute {
                loadFromDisk(file)
            }
        }
    }

    fun get(gameType: String, roomCode: String): Entry? {
        val key = compositeKey(gameType, roomCode) ?: return null
        return entries[key]
    }

    fun put(
        gameType: String,
        roomCode: String,
        rawStatus: String,
        notFound: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): Entry {
        val normGame = normalizeKeyPart(gameType)
        val normCode = normalizeKeyPart(roomCode)
        val normalizedStatus = normalizeStatus(rawStatus, notFound)
        val terminal = notFound || isTerminalStatus(normalizedStatus)
        val candidate = Entry(
            gameType = normGame,
            roomCode = normCode,
            status = normalizedStatus,
            rawStatus = rawStatus.trim().ifBlank { normalizedStatus.name },
            isTerminal = terminal,
            updatedAtMs = nowMs,
            lastVerifiedAtMs = nowMs,
            notFound = notFound
        )
        if (normGame.isBlank() || normCode.isBlank()) return candidate

        val key = "$normGame:$normCode"
        var persistedEntry: Entry = candidate
        entries.compute(key) { _, prev ->
            if (prev != null && prev.isClosedOrEnded && !candidate.isClosedOrEnded) {
                // Monotone finality: never regress a closed/ended/deleted room back to open.
                persistedEntry = prev.copy(
                    lastVerifiedAtMs = maxOf(prev.lastVerifiedAtMs, nowMs)
                )
                persistedEntry
            } else if (prev != null && prev.isClosedOrEnded && candidate.isClosedOrEnded) {
                // Preserve negative-cache flag if already known deleted/notFound.
                persistedEntry = candidate.copy(
                    notFound = prev.notFound || candidate.notFound,
                    updatedAtMs = maxOf(prev.updatedAtMs, nowMs),
                    lastVerifiedAtMs = maxOf(prev.lastVerifiedAtMs, nowMs)
                )
                persistedEntry
            } else {
                persistedEntry = candidate
                candidate
            }
        }

        pruneIfNeeded()
        scheduleFlush()
        return persistedEntry
    }

    fun markClosed(
        gameType: String,
        roomCode: String,
        reason: String = "CLOSED",
        nowMs: Long = System.currentTimeMillis()
    ): Entry {
        val normGame = normalizeKeyPart(gameType)
        val normCode = normalizeKeyPart(roomCode)
        val parsed = normalizeStatus(reason, notFound = false)
        val terminalStatus = if (isTerminalStatus(parsed)) parsed else CachedRoomStatus.CLOSED
        val cleanRaw = reason.trim().ifBlank { terminalStatus.name }
        val entry = Entry(
            gameType = normGame,
            roomCode = normCode,
            status = terminalStatus,
            rawStatus = cleanRaw,
            isTerminal = true,
            updatedAtMs = nowMs,
            lastVerifiedAtMs = nowMs,
            notFound = false
        )
        if (normGame.isBlank() || normCode.isBlank()) return entry

        val key = "$normGame:$normCode"
        var persistedEntry = entry
        entries.compute(key) { _, prev ->
            persistedEntry = if (prev != null) {
                entry.copy(
                    notFound = prev.notFound,
                    updatedAtMs = maxOf(prev.updatedAtMs, nowMs),
                    lastVerifiedAtMs = maxOf(prev.lastVerifiedAtMs, nowMs)
                )
            } else {
                entry
            }
            persistedEntry
        }

        pruneIfNeeded()
        scheduleFlush()
        return persistedEntry
    }

    fun shouldRevalidate(
        entry: Entry?,
        nowMs: Long = System.currentTimeMillis(),
        maxAgeMs: Long = DEFAULT_MAX_AGE_MS
    ): Boolean {
        if (entry == null) return true
        if (entry.isClosedOrEnded) return false
        if (maxAgeMs <= 0L) return true
        return (nowMs - entry.lastVerifiedAtMs) >= maxAgeMs
    }

    fun normalizeStatus(rawStatus: String, notFound: Boolean = false): CachedRoomStatus {
        val token = rawStatus.trim().uppercase()
        val parsed = when {
            token.isBlank() -> CachedRoomStatus.UNKNOWN
            token in setOf(
                "FINISHED", "ENDED", "COMPLETED", "OVER", "DONE", "FINAL",
                "MATCH_FINISHED", "GAME_OVER", "CHECKMATE", "RESIGNED", "DRAW", "STALEMATE"
            ) -> CachedRoomStatus.FINISHED
            token in setOf(
                "EXPIRED", "NOT_FOUND", "MISSING", "DELETED", "GONE", "TIMEOUT", "TIMED_OUT"
            ) -> CachedRoomStatus.EXPIRED
            token in setOf(
                "CANCELLED", "CANCELED", "ABORTED", "ABANDONED", "DISMISSED",
                "FORFEITED", "HOST_CLOSED"
            ) -> CachedRoomStatus.CANCELLED
            token in setOf(
                "CLOSED", "CLOSE", "ALL_PLAYERS_LEFT", "EMPTY", "LEFT"
            ) -> CachedRoomStatus.CLOSED
            token in setOf(
                "PLAYING", "ACTIVE", "LIVE", "IN_PROGRESS", "STARTED", "ONGOING", "ROLL", "MOVE"
            ) -> CachedRoomStatus.PLAYING
            token in setOf(
                "WAITING", "OPEN", "LOBBY", "PENDING", "CREATED", "JOINABLE"
            ) -> CachedRoomStatus.WAITING
            token.contains("FINISH") || token.contains("COMPLETE") -> CachedRoomStatus.FINISHED
            token.contains("EXPIRE") || token.contains("NOT_FOUND") || token.contains("DELETE") -> CachedRoomStatus.EXPIRED
            token.contains("CANCEL") || token.contains("ABORT") || token.contains("ABANDON") -> CachedRoomStatus.CANCELLED
            token.contains("CLOSE") -> CachedRoomStatus.CLOSED
            else -> CachedRoomStatus.UNKNOWN
        }
        return if (notFound && !isTerminalStatus(parsed)) CachedRoomStatus.EXPIRED else parsed
    }

    fun isTerminalStatus(status: CachedRoomStatus): Boolean =
        status == CachedRoomStatus.CLOSED ||
            status == CachedRoomStatus.FINISHED ||
            status == CachedRoomStatus.EXPIRED ||
            status == CachedRoomStatus.CANCELLED

    fun clearForTesting() {
        entries.clear()
        pendingFlush?.cancel(false)
        pendingFlush = null
        cacheFile = null
        initialized.set(false)
    }

    private fun normalizeKeyPart(value: String): String = value.trim().uppercase()

    private fun compositeKey(gameType: String, roomCode: String): String? {
        val g = normalizeKeyPart(gameType)
        val c = normalizeKeyPart(roomCode)
        if (g.isBlank() || c.isBlank()) return null
        return "$g:$c"
    }

    private fun pruneIfNeeded() {
        if (entries.size <= MAX_ENTRIES) return
        val overflow = entries.size - MAX_ENTRIES
        // Evict oldest non-terminal entries first, then oldest terminal entries if still over cap.
        val evictionCandidates = entries.entries
            .sortedWith(
                compareBy<Map.Entry<String, Entry>> { it.value.isClosedOrEnded }
                    .thenBy { it.value.updatedAtMs }
            )
            .take(overflow)
        for (candidate in evictionCandidates) {
            entries.remove(candidate.key, candidate.value)
        }
    }

    private fun scheduleFlush() {
        val target = cacheFile ?: return
        synchronized(ioLock) {
            pendingFlush?.cancel(false)
            pendingFlush = flushExecutor.schedule({
                persistToDisk(target)
            }, FLUSH_DEBOUNCE_MS, TimeUnit.MILLISECONDS)
        }
    }

    private fun loadFromDisk(file: File) {
        synchronized(ioLock) {
            runCatching {
                if (!file.exists() || !file.isFile) return
                val raw = file.readText(Charsets.UTF_8).trim()
                if (raw.isBlank()) return
                val arr = if (raw.startsWith("{")) {
                    JSONObject(raw).optJSONArray("entries") ?: return
                } else {
                    JSONArray(raw)
                }
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val gameType = normalizeKeyPart(obj.optString("g"))
                    val roomCode = normalizeKeyPart(obj.optString("c"))
                    if (gameType.isBlank() || roomCode.isBlank()) continue
                    val notFound = obj.optBoolean("nf", false)
                    val rawStatus = obj.optString("rs")
                    val status = normalizeStatus(obj.optString("s").ifBlank { rawStatus }, notFound)
                    val isTerminal = obj.optBoolean("t", false) || notFound || isTerminalStatus(status)
                    val updatedAt = obj.optLong("u", 0L)
                    val verifiedAt = obj.optLong("v", updatedAt)
                    val diskEntry = Entry(
                        gameType = gameType,
                        roomCode = roomCode,
                        status = status,
                        rawStatus = rawStatus.ifBlank { status.name },
                        isTerminal = isTerminal,
                        updatedAtMs = updatedAt,
                        lastVerifiedAtMs = verifiedAt,
                        notFound = notFound
                    )
                    val key = "$gameType:$roomCode"
                    entries.compute(key) { _, live ->
                        when {
                            live == null -> diskEntry
                            live.isClosedOrEnded && !diskEntry.isClosedOrEnded -> live
                            diskEntry.isClosedOrEnded && !live.isClosedOrEnded -> diskEntry
                            live.updatedAtMs >= diskEntry.updatedAtMs -> live
                            else -> diskEntry
                        }
                    }
                }
                pruneIfNeeded()
            }.onFailure { err ->
                runCatching { Log.w(TAG, "loadFromDisk failed: ${err.message}") }
            }
        }
    }

    private fun persistToDisk(target: File) {
        synchronized(ioLock) {
            runCatching {
                val parent = target.parentFile
                if (parent != null && !parent.exists()) parent.mkdirs()
                val snapshot = entries.values
                    .sortedWith(
                        compareByDescending<Entry> { it.isClosedOrEnded }
                            .thenByDescending { it.updatedAtMs }
                    )
                    .take(MAX_ENTRIES)
                val arr = JSONArray()
                for (entry in snapshot) {
                    arr.put(
                        JSONObject().apply {
                            put("g", entry.gameType)
                            put("c", entry.roomCode)
                            put("s", entry.status.name)
                            put("rs", entry.rawStatus)
                            put("t", entry.isTerminal)
                            put("u", entry.updatedAtMs)
                            put("v", entry.lastVerifiedAtMs)
                            put("nf", entry.notFound)
                        }
                    )
                }
                val wrapper = JSONObject().apply {
                    put("updatedAt", System.currentTimeMillis())
                    put("entries", arr)
                }
                val content = wrapper.toString()
                val tmp = File(parent, "${target.name}.tmp")
                FileOutputStream(tmp).use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                    out.flush()
                    runCatching { out.fd.sync() }
                }
                if (target.exists() && !tmp.renameTo(target)) {
                    target.delete()
                    if (!tmp.renameTo(target)) {
                        FileOutputStream(target).use { out ->
                            out.write(content.toByteArray(Charsets.UTF_8))
                            out.flush()
                            runCatching { out.fd.sync() }
                        }
                        tmp.delete()
                    }
                } else if (!target.exists() && !tmp.renameTo(target)) {
                    FileOutputStream(target).use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                        out.flush()
                        runCatching { out.fd.sync() }
                    }
                    tmp.delete()
                }
            }.onFailure { err ->
                runCatching { Log.w(TAG, "persistToDisk failed: ${err.message}") }
            }
        }
    }
}
