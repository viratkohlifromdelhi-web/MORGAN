package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/**
 * Shared playback repeat mode used by both [SoloMusicPlayer] and [com.example.audio.VaultRecordingPlayer].
 */
enum class RepeatMode(val label: String) {
    OFF("OFF"),
    ALL("ALL"),
    ONE("ONE")
}

/**
 * Shared 150 MB bounded Media3 SimpleCache (`cacheDir/music_cache`).
 * Finite Vault & Audius HQ tracks cache automatically for instant replay and resilient playback.
 */
@OptIn(UnstableApi::class)
object MorganMusicCache {
    private const val MAX_MUSIC_CACHE_BYTES = 150L * 1024L * 1024L
    private const val MUSIC_CACHE_DIR = "music_cache"

    @Volatile
    private var cacheInstance: SimpleCache? = null

    fun cacheDirectory(context: Context): File =
        File(context.applicationContext.cacheDir, MUSIC_CACHE_DIR)

    @Synchronized
    fun getCache(context: Context): SimpleCache {
        cacheInstance?.let { return it }
        val appCtx = context.applicationContext
        val dir = cacheDirectory(appCtx).apply { if (!exists()) mkdirs() }
        val evictor = LeastRecentlyUsedCacheEvictor(MAX_MUSIC_CACHE_BYTES)
        val dbProvider = StandaloneDatabaseProvider(appCtx)
        return SimpleCache(dir, evictor, dbProvider).also { cacheInstance = it }
    }

    fun buildHttpFactory(userAgent: String): DefaultHttpDataSource.Factory =
        DefaultHttpDataSource.Factory()
            .setUserAgent(userAgent)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(15_000)
            .setDefaultRequestProperties(
                mapOf(
                    "Accept" to "*/*",
                    "Icy-MetaData" to "0"
                )
            )

    fun buildMediaSourceFactory(
        context: Context,
        userAgent: String,
        useDiskCache: Boolean
    ): DefaultMediaSourceFactory {
        val appCtx = context.applicationContext
        val upstreamFactory = DefaultDataSource.Factory(appCtx, buildHttpFactory(userAgent))
        if (!useDiskCache) {
            return DefaultMediaSourceFactory(upstreamFactory)
        }
        val cacheFactory = CacheDataSource.Factory()
            .setCache(getCache(appCtx))
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        return DefaultMediaSourceFactory(cacheFactory)
    }
}

/**
 * Low-frequency reactive playback state for both Solo Listening and Direct HQ Stereo Room DJ mode.
 * Intentionally excludes high-frequency playback position ticks (isolated in [SoloPlaybackProgress])
 * so observing screens and game boards NEVER recompose during playback.
 */
data class SoloPlaybackState(
    val activeTrack: DjTrack? = null,
    val status: DjPlaybackStatus = DjPlaybackStatus.IDLE,
    val durationMs: Long = 0L,
    val volume: Int = 75,
    val localMuted: Boolean = false,
    val isRoomSynced: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val playbackSpeed: Float = 1f,
    val queue: List<DjTrack> = emptyList(),
    val queueIndex: Int = -1,
    val errorMessage: String? = null,
    val toastMessage: String? = null
) {
    val isActive: Boolean
        get() = activeTrack != null && (
            status == DjPlaybackStatus.BUFFERING ||
                status == DjPlaybackStatus.PLAYING ||
                status == DjPlaybackStatus.PAUSED ||
                status == DjPlaybackStatus.FAILED
            )

    val isPlaying: Boolean
        get() = status == DjPlaybackStatus.PLAYING

    val isBuffering: Boolean
        get() = status == DjPlaybackStatus.BUFFERING

    val isFailed: Boolean
        get() = status == DjPlaybackStatus.FAILED

    val isSeekable: Boolean
        get() = activeTrack != null && !activeTrack.isRadio && durationMs > 0L
}

/**
 * High-frequency playback position state strictly isolated from [SoloPlaybackState].
 * Collected ONLY inside the DJ Deck seek bar, expanded progress bar, and mini-player time label
 * so game boards, headers, and chat lists suffer zero recompositions from seek progress updates.
 */
data class SoloPlaybackProgress(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

/**
 * High-reliability HQ Stereo Music Player backed by AndroidX Media3 [ExoPlayer].
 *
 * - Direct HQ stereo playback for BOTH Solo Listening AND synchronized Room DJ mode (avoiding
 *   Agora's mono/voice-codec `startAudioMixing` compression while keeping Agora strictly for Voice).
 * - Uses `150 MB` LRU [MorganMusicCache] for finite tracks, bypasses cache for live Radio streams,
 *   supports cross-protocol redirects, `15s` connect/read timeouts, corrupt-file eviction, and
 *   automatic HTTP `401`/`403` URL refresh + single retry with backoff.
 * - Uses `C.USAGE_MEDIA` + `C.AUDIO_CONTENT_TYPE_MUSIC` with `handleAudioFocus = false` so game
 *   `SoundPool` SFX and Agora Voice Chat are never interrupted.
 * - Smart Auto-Ducking scales strictly against the current room volume (NEVER hardcoded `1.0f`).
 */
object SoloMusicPlayer {
    private const val TAG = "SoloMusicPlayer"
    private const val USER_AGENT = "MorganAndroid/1.0"
    private const val STREAM_UNAVAILABLE_MSG = "Couldn't load track • Tap to retry"
    private const val VOICE_DUCK_FACTOR = 0.28f
    private const val DUCK_DOWN_DURATION_MS = 160L
    private const val DUCK_UP_DURATION_MS = 360L
    private const val REMOTE_DRIFT_TOLERANCE_MS = 1_800L

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var appContext: Context? = null

    private var exoPlayer: ExoPlayer? = null
    private val playbackGeneration = AtomicLong(0L)

    @Volatile
    private var activeGeneration: Long = 0L

    @Volatile
    private var activeTrackRef: DjTrack? = null

    @Volatile
    private var activeSourceUsed: String = ""

    @Volatile
    private var activeRetryAttempted: Boolean = false

    @Volatile
    private var activeUrlRefreshAttempted: Boolean = false

    @Volatile
    private var activeIsRoomSynced: Boolean = false

    @Volatile
    private var pendingInitialSeekMs: Long = 0L

    @Volatile
    private var pendingPlayWhenReady: Boolean = true

    @Volatile
    private var onRoomStatusCallback: ((DjPlaybackStatus, Long, String?) -> Unit)? = null

    @Volatile
    private var progressJob: Job? = null

    @Volatile
    private var voiceDuckActive: Boolean = false

    @Volatile
    private var duckMultiplier: Float = 1.0f

    @Volatile
    private var duckJob: Job? = null

    private val _state = MutableStateFlow(SoloPlaybackState())
    val state: StateFlow<SoloPlaybackState> = _state.asStateFlow()

    private val _progress = MutableStateFlow(SoloPlaybackProgress())
    val progress: StateFlow<SoloPlaybackProgress> = _progress.asStateFlow()

    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
    }

    fun clearToast() {
        _state.update { it.copy(toastMessage = null) }
    }

    fun getCurrentPositionMs(): Long = _progress.value.positionMs.coerceAtLeast(0L)

    fun getCurrentDurationMs(): Long = _progress.value.durationMs.coerceAtLeast(_state.value.durationMs).coerceAtLeast(0L)

    /**
     * Plays a Community Music Vault audio track in Solo Listening mode.
     */
    fun playVaultTrack(context: Context, track: SharedTrack) {
        val appCtx = context.applicationContext
        init(appCtx)
        val cacheName = SharedMusicRepository.cacheFileName(track.id, track.fileExtension)
        val cachedFile = MediaFileCache.getNamedFile(appCtx, cacheName)?.takeIf { it.length() > 0L }
            ?: MediaFileCache.getNamedFile(appCtx, SharedMusicRepository.cacheFileName(track.id, "mp3"))
                ?.takeIf { it.length() > 0L }
        if (cachedFile == null && track.audioUrl.isNotBlank()) {
            MediaFileCache.prefetchNamedFileInBackground(
                context = appCtx,
                fileName = cacheName,
                rawUrl = track.audioUrl
            )
        }

        playTrack(
            track = track.toDjTrack(),
            sourcePathOverride = cachedFile?.absolutePath
        )

        ioScope.launch {
            SharedMusicRepository.incrementPlayCount(track.id)
        }
    }

    /**
     * Plays a Community Vault track while populating the active Up Next queue so Next/Prev,
     * Shuffle, and Repeat work immediately.
     */
    fun playVaultTrackFromQueue(context: Context, tracks: List<SharedTrack>, track: SharedTrack) {
        val djQueue = tracks.map { it.toDjTrack() }
        val idx = djQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        _state.update { it.copy(queue = djQueue, queueIndex = idx) }
        playVaultTrack(context, track)
    }

    fun setQueue(tracks: List<DjTrack>, startIndex: Int = 0) {
        val clampedIdx = if (tracks.isEmpty()) -1 else startIndex.coerceIn(0, tracks.lastIndex)
        _state.update { it.copy(queue = tracks, queueIndex = clampedIdx) }
    }

    fun playTrackFromQueue(tracks: List<DjTrack>, track: DjTrack) {
        val idx = tracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        _state.update { it.copy(queue = tracks, queueIndex = idx) }
        playTrack(track)
    }

    fun enqueueNext(track: DjTrack) {
        _state.update { st ->
            val current = st.queue.toMutableList()
            current.removeAll { it.id == track.id }
            val insertAt = if (st.queueIndex >= 0) (st.queueIndex + 1).coerceAtMost(current.size) else current.size
            current.add(insertAt, track)
            val newIdx = st.activeTrack?.id?.let { id -> current.indexOfFirst { it.id == id } } ?: st.queueIndex
            st.copy(queue = current, queueIndex = newIdx, toastMessage = "Queued next: ${track.title}")
        }
    }

    fun addToQueue(track: DjTrack) {
        _state.update { st ->
            if (st.queue.any { it.id == track.id }) return@update st
            val next = st.queue + track
            val newIdx = if (st.queueIndex >= 0) st.queueIndex else st.activeTrack?.id?.let { id -> next.indexOfFirst { it.id == id } } ?: -1
            st.copy(queue = next, queueIndex = newIdx, toastMessage = "Added to queue")
        }
    }

    fun removeFromQueue(trackId: String) {
        _state.update { st ->
            val next = st.queue.filterNot { it.id == trackId }
            val newIdx = st.activeTrack?.id?.let { id -> next.indexOfFirst { it.id == id } } ?: -1
            st.copy(queue = next, queueIndex = newIdx)
        }
    }

    fun clearQueue() {
        _state.update { st ->
            val keep = st.activeTrack?.let { listOf(it) }.orEmpty()
            st.copy(queue = keep, queueIndex = if (keep.isNotEmpty()) 0 else -1)
        }
    }

    fun jumpToQueueIndex(index: Int): Boolean {
        val q = _state.value.queue
        if (index !in q.indices) return false
        val target = q[index]
        _state.update { it.copy(queueIndex = index) }
        playTrack(target)
        return true
    }

    fun toggleShuffle(): Boolean {
        val next = !_state.value.shuffleEnabled
        _state.update { it.copy(shuffleEnabled = next) }
        return next
    }

    fun cycleRepeatMode(): RepeatMode {
        val next = when (_state.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        _state.update { it.copy(repeatMode = next) }
        return next
    }

    fun setPlaybackSpeed(speed: Float): Float {
        val clamped = speed.coerceIn(0.5f, 2f)
        _state.update { it.copy(playbackSpeed = clamped) }
        if (!activeIsRoomSynced) {
            mainScope.launch {
                runCatching { exoPlayer?.playbackParameters = PlaybackParameters(clamped) }
            }
        }
        return clamped
    }

    fun cyclePlaybackSpeed(): Float {
        val cur = _state.value.playbackSpeed
        val next = when {
            cur < 1.1f -> 1.25f
            cur < 1.35f -> 1.5f
            cur < 1.75f -> 2f
            else -> 1f
        }
        return setPlaybackSpeed(next)
    }

    fun playNext(allowWrap: Boolean = true): Boolean {
        val st = _state.value
        val q = st.queue
        if (q.isEmpty()) return false
        val activeId = st.activeTrack?.id
        val curIdx = if (st.queueIndex in q.indices) st.queueIndex else q.indexOfFirst { it.id == activeId }
        val nextIdx = if (st.shuffleEnabled && q.size > 1) {
            val candidates = q.indices.filter { it != curIdx }
            candidates[Random.nextInt(candidates.size)]
        } else {
            val candidate = curIdx + 1
            when {
                curIdx < 0 -> 0
                candidate < q.size -> candidate
                allowWrap -> 0
                else -> return false
            }
        }
        val target = q[nextIdx]
        _state.update { it.copy(queueIndex = nextIdx) }
        playTrack(target)
        return true
    }

    fun playPrevious(): Boolean {
        val st = _state.value
        val q = st.queue
        if (q.isEmpty()) return false
        if (_progress.value.positionMs > 3_000L && st.isSeekable) {
            seekTo(0L)
            return true
        }
        val activeId = st.activeTrack?.id
        val curIdx = if (st.queueIndex in q.indices) st.queueIndex else q.indexOfFirst { it.id == activeId }
        val prevIdx = if (curIdx <= 0) q.lastIndex else curIdx - 1
        _state.update { it.copy(queueIndex = prevIdx) }
        playTrack(q[prevIdx])
        return true
    }

    /**
     * Starts or switches a track in **direct HQ stereo synchronized Room DJ mode**.
     * Called by [VoiceCallManager] when a user starts a Room DJ track or syncs to a remote DJ.
     */
    fun playSyncedRoomTrack(
        track: DjTrack,
        startPositionMs: Long,
        shouldPlay: Boolean,
        volumePercent: Int,
        sourcePathOverride: String? = null,
        onStatusChanged: ((DjPlaybackStatus, Long, String?) -> Unit)? = null
    ) {
        val ctx = appContext ?: run {
            Log.e(TAG, "SoloMusicPlayer.init(context) missing for Room DJ playback")
            onStatusChanged?.invoke(DjPlaybackStatus.FAILED, 0L, STREAM_UNAVAILABLE_MSG)
            return
        }
        val localValid = sourcePathOverride?.takeIf { it.isNotBlank() }?.let { path ->
            if (path.startsWith("http://", ignoreCase = true) || path.startsWith("https://", ignoreCase = true)) {
                path
            } else {
                val f = File(path.removePrefix("file://"))
                if (f.exists() && f.length() > 0L) f.absolutePath else null
            }
        }
        val rawSource = localValid ?: track.streamUrl.trim()
        if (rawSource.isBlank()) {
            onStatusChanged?.invoke(DjPlaybackStatus.FAILED, 0L, STREAM_UNAVAILABLE_MSG)
            return
        }

        activeIsRoomSynced = true
        onRoomStatusCallback = onStatusChanged
        startTrackInternal(
            ctx = ctx,
            track = track,
            rawSource = rawSource,
            volumePercent = volumePercent.coerceIn(0, 100),
            startPositionMs = startPositionMs.coerceAtLeast(0L),
            playWhenReady = shouldPlay,
            isRoomSynced = true
        )
    }

    /**
     * Applies remote RTDB `djState` updates (play/pause, volume, or seek) to an already-loaded
     * synchronized Room DJ track without jittery micro-seeks.
     */
    fun applyRemoteRoomSync(
        trackId: String,
        targetPositionMs: Long,
        shouldPlay: Boolean,
        volumePercent: Int,
        forceSeek: Boolean
    ) {
        val current = _state.value
        if (!activeIsRoomSynced || current.activeTrack?.id != trackId) return
        val clampedVol = volumePercent.coerceIn(0, 100)
        _state.update { it.copy(volume = clampedVol) }

        mainScope.launch {
            val player = exoPlayer ?: return@launch
            runCatching { player.volume = effectiveVolumeScalar(clampedVol) }

            val track = current.activeTrack
            if (track != null && !track.isRadio && targetPositionMs >= 0L) {
                val playerPos = player.currentPosition.coerceAtLeast(0L)
                val drift = kotlin.math.abs(targetPositionMs - playerPos)
                if (forceSeek || drift > REMOTE_DRIFT_TOLERANCE_MS) {
                    val maxDur = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: current.durationMs
                    val clampedTarget = if (maxDur > 0L) targetPositionMs.coerceIn(0L, maxDur) else targetPositionMs
                    runCatching { player.seekTo(clampedTarget) }
                    _progress.update { it.copy(positionMs = clampedTarget) }
                }
            }

            if (shouldPlay && !player.playWhenReady) {
                if (player.playbackState == Player.STATE_ENDED) {
                    runCatching { player.seekTo(0L) }
                }
                runCatching { player.play() }
                val nextStatus = if (player.playbackState == Player.STATE_BUFFERING) {
                    DjPlaybackStatus.BUFFERING
                } else {
                    DjPlaybackStatus.PLAYING
                }
                _state.update { it.copy(status = nextStatus, errorMessage = null) }
                if (track != null && !track.isRadio) startProgressTicker(activeGeneration)
            } else if (!shouldPlay && player.playWhenReady) {
                runCatching { player.pause() }
                stopProgressTicker()
                _state.update { it.copy(status = DjPlaybackStatus.PAUSED) }
            }
        }
    }

    /**
     * Plays any [DjTrack] (Vault audio, Live Radio, or Audius On-Demand) in Solo Listening mode.
     */
    fun playTrack(
        track: DjTrack,
        sourcePathOverride: String? = null
    ) {
        val rawSource = sourcePathOverride?.takeIf { path ->
            if (path.isBlank()) false
            else if (path.startsWith("http://", ignoreCase = true) || path.startsWith("https://", ignoreCase = true)) true
            else File(path.removePrefix("file://")).let { it.exists() && it.length() > 0L }
        } ?: track.streamUrl.trim()

        if (rawSource.isBlank()) {
            _state.update {
                it.copy(
                    activeTrack = track,
                    status = DjPlaybackStatus.FAILED,
                    errorMessage = STREAM_UNAVAILABLE_MSG,
                    toastMessage = STREAM_UNAVAILABLE_MSG
                )
            }
            return
        }

        val ctx = appContext ?: run {
            Log.e(TAG, "SoloMusicPlayer.init(context) has not been called yet")
            _state.update { it.copy(toastMessage = STREAM_UNAVAILABLE_MSG) }
            return
        }

        activeIsRoomSynced = false
        onRoomStatusCallback = null
        startTrackInternal(
            ctx = ctx,
            track = track,
            rawSource = rawSource,
            volumePercent = _state.value.volume.coerceIn(0, 100),
            startPositionMs = 0L,
            playWhenReady = true,
            isRoomSynced = false
        )
    }

    private fun startTrackInternal(
        ctx: Context,
        track: DjTrack,
        rawSource: String,
        volumePercent: Int,
        startPositionMs: Long,
        playWhenReady: Boolean,
        isRoomSynced: Boolean
    ) {
        val generation = playbackGeneration.incrementAndGet()
        activeGeneration = generation
        activeTrackRef = track
        activeRetryAttempted = false
        activeUrlRefreshAttempted = false
        pendingInitialSeekMs = startPositionMs.coerceAtLeast(0L)
        pendingPlayWhenReady = playWhenReady
        stopProgressTicker()

        val initialDurationMs = if (!track.isRadio && track.durationSec > 0) {
            track.durationSec * 1000L
        } else {
            0L
        }

        val clampedStart = if (initialDurationMs > 0L) {
            startPositionMs.coerceIn(0L, initialDurationMs)
        } else {
            startPositionMs.coerceAtLeast(0L)
        }

        val prevState = _state.value
        val resolvedIdx = prevState.queue.indexOfFirst { it.id == track.id }
            .takeIf { it >= 0 } ?: prevState.queueIndex
        _progress.value = SoloPlaybackProgress(positionMs = clampedStart, durationMs = initialDurationMs)
        _state.value = SoloPlaybackState(
            activeTrack = track,
            status = DjPlaybackStatus.BUFFERING,
            durationMs = initialDurationMs,
            volume = volumePercent.coerceIn(0, 100),
            localMuted = prevState.localMuted,
            isRoomSynced = isRoomSynced,
            shuffleEnabled = prevState.shuffleEnabled,
            repeatMode = prevState.repeatMode,
            playbackSpeed = prevState.playbackSpeed,
            queue = prevState.queue,
            queueIndex = resolvedIdx,
            errorMessage = null,
            toastMessage = null
        )

        ioScope.launch {
            val mediaUri = resolveMediaUri(rawSource, track.sourceType)
            if (playbackGeneration.get() != generation) return@launch
            activeSourceUsed = mediaUri.toString()

            withContext(Dispatchers.Main.immediate) {
                if (playbackGeneration.get() != generation) return@withContext
                startExoPlaybackOnMain(
                    context = ctx,
                    mediaUri = mediaUri,
                    track = track,
                    volumePercent = _state.value.volume,
                    startPositionMs = pendingInitialSeekMs,
                    playWhenReady = pendingPlayWhenReady,
                    generation = generation
                )
            }
        }
    }

    fun retryActiveTrack() {
        val track = _state.value.activeTrack ?: activeTrackRef ?: return
        val wasRoom = activeIsRoomSynced
        val savedCb = onRoomStatusCallback
        val savedPos = _progress.value.positionMs.coerceAtLeast(0L)
        if (wasRoom) {
            playSyncedRoomTrack(
                track = track,
                startPositionMs = savedPos,
                shouldPlay = true,
                volumePercent = _state.value.volume,
                onStatusChanged = savedCb
            )
        } else {
            playTrack(track)
        }
    }

    fun togglePauseResume() {
        val current = _state.value
        val track = current.activeTrack ?: return
        when (current.status) {
            DjPlaybackStatus.PLAYING -> {
                stopProgressTicker()
                _state.update { it.copy(status = DjPlaybackStatus.PAUSED) }
                mainScope.launch {
                    runCatching { exoPlayer?.pause() }
                }
            }
            DjPlaybackStatus.PAUSED -> {
                val generation = activeGeneration
                mainScope.launch {
                    val player = exoPlayer
                    if (player == null || player.playbackState == Player.STATE_IDLE) {
                        playTrack(track)
                        return@launch
                    }
                    if (player.playbackState == Player.STATE_ENDED) {
                        runCatching { player.seekTo(0L) }
                        _progress.update { it.copy(positionMs = 0L) }
                    }
                    val nextStatus = if (player.playbackState == Player.STATE_BUFFERING) {
                        DjPlaybackStatus.BUFFERING
                    } else {
                        DjPlaybackStatus.PLAYING
                    }
                    _state.update { it.copy(status = nextStatus, errorMessage = null, toastMessage = null) }
                    runCatching {
                        player.volume = effectiveVolumeScalar(_state.value.volume)
                        player.play()
                    }
                    if (!track.isRadio) {
                        startProgressTicker(generation)
                    }
                }
            }
            DjPlaybackStatus.FAILED -> {
                retryActiveTrack()
            }
            else -> Unit
        }
    }

    fun seekTo(targetMs: Long) {
        val current = _state.value
        if (!current.isSeekable) return
        val maxDur = _progress.value.durationMs.takeIf { it > 0L } ?: current.durationMs
        val clamped = targetMs.coerceIn(0L, maxDur.coerceAtLeast(1L))
        _progress.update {
            it.copy(positionMs = clamped, durationMs = maxDur)
        }
        mainScope.launch {
            runCatching { exoPlayer?.seekTo(clamped) }
        }
    }

    fun setVolume(volumePercent: Int) {
        val clamped = volumePercent.coerceIn(0, 100)
        _state.update { it.copy(volume = clamped) }
        mainScope.launch {
            runCatching { exoPlayer?.volume = effectiveVolumeScalar(clamped) }
        }
    }

    fun setLocalMuted(muted: Boolean) {
        _state.update { it.copy(localMuted = muted) }
        mainScope.launch {
            runCatching { exoPlayer?.volume = effectiveVolumeScalar(_state.value.volume) }
        }
    }

    fun toggleLocalMute(): Boolean {
        val next = !_state.value.localMuted
        setLocalMuted(next)
        return next
    }

    /**
     * Smoothly ducks music playback volume while someone speaks inside an active Agora voice
     * channel (Smart Auto-Ducking) and restores to **`roomVolume`** (NEVER hardcoded `1.0f`).
     */
    fun setVoiceSpeechDucking(active: Boolean) {
        if (voiceDuckActive == active) return
        voiceDuckActive = active
        val target = if (active) VOICE_DUCK_FACTOR else 1.0f
        val start = duckMultiplier
        val steps = if (active) 8 else 12
        val totalMs = if (active) DUCK_DOWN_DURATION_MS else DUCK_UP_DURATION_MS
        val stepDelayMs = (totalMs / steps).coerceAtLeast(16L)

        duckJob?.cancel()
        duckJob = mainScope.launch {
            for (i in 1..steps) {
                val frac = i.toFloat() / steps.toFloat()
                duckMultiplier = start + (target - start) * frac
                runCatching {
                    exoPlayer?.volume = effectiveVolumeScalar(_state.value.volume)
                }
                delay(stepDelayMs)
            }
            duckMultiplier = target
            runCatching {
                exoPlayer?.volume = effectiveVolumeScalar(_state.value.volume)
            }
        }
    }

    private fun effectiveVolumeScalar(volumePercent: Int): Float {
        if (_state.value.localMuted) return 0f
        return (volumePercent.coerceIn(0, 100) / 100f) * duckMultiplier.coerceIn(0f, 1f)
    }

    /**
     * Immediately stops playback. If [onlyIfRoomSynced] is true, leaves local solo tracks alone.
     */
    fun stop(onlyIfRoomSynced: Boolean = false) {
        if (onlyIfRoomSynced && !activeIsRoomSynced) return
        playbackGeneration.incrementAndGet()
        activeTrackRef = null
        activeSourceUsed = ""
        activeIsRoomSynced = false
        onRoomStatusCallback = null
        voiceDuckActive = false
        duckMultiplier = 1.0f
        duckJob?.cancel()
        duckJob = null
        stopProgressTicker()
        _progress.value = SoloPlaybackProgress()
        val prev = _state.value
        if (prev.activeTrack != null || prev.status != DjPlaybackStatus.IDLE) {
            _state.value = SoloPlaybackState(
                volume = prev.volume,
                localMuted = prev.localMuted,
                shuffleEnabled = prev.shuffleEnabled,
                repeatMode = prev.repeatMode,
                playbackSpeed = prev.playbackSpeed,
                queue = prev.queue,
                queueIndex = prev.queueIndex
            )
        }
        mainScope.launch {
            runCatching {
                exoPlayer?.stop()
                exoPlayer?.clearMediaItems()
            }
        }
    }

    /**
     * Releases the singleton ExoPlayer instance cleanly to reclaim audio decoder resources.
     * Safe to invoke from any thread; subsequent playback calls lazily recreate the player.
     */
    fun release() {
        playbackGeneration.incrementAndGet()
        activeTrackRef = null
        activeSourceUsed = ""
        activeIsRoomSynced = false
        onRoomStatusCallback = null
        voiceDuckActive = false
        duckMultiplier = 1.0f
        duckJob?.cancel()
        duckJob = null
        stopProgressTicker()
        _progress.value = SoloPlaybackProgress()
        val currentVolume = _state.value.volume
        val keepMuted = _state.value.localMuted
        _state.value = SoloPlaybackState(volume = currentVolume, localMuted = keepMuted)
        mainScope.launch {
            runCatching {
                exoPlayer?.removeListener(playerListener)
                exoPlayer?.stop()
                exoPlayer?.clearMediaItems()
                exoPlayer?.release()
            }
            exoPlayer = null
        }
    }

    private suspend fun resolveMediaUri(
        rawSource: String,
        sourceType: DjSourceType? = null
    ): Uri {
        val trimmed = rawSource.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            val file = File(trimmed.removePrefix("file://"))
            return if (file.exists() && file.length() > 0L) Uri.fromFile(file) else Uri.parse(trimmed)
        }
        val finalUrl = RoomDjRepository.resolvePlayableStreamUrl(trimmed, sourceType)
        return Uri.parse(finalUrl)
    }

    @OptIn(UnstableApi::class)
    private fun getOrCreatePlayerOnMain(context: Context): ExoPlayer {
        exoPlayer?.let { return it }

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        return ExoPlayer.Builder(context.applicationContext)
            .setAudioAttributes(audioAttrs, /* handleAudioFocus = */ false)
            .build()
            .also { player ->
                player.addListener(playerListener)
                exoPlayer = player
            }
    }

    @OptIn(UnstableApi::class)
    private fun startExoPlaybackOnMain(
        context: Context,
        mediaUri: Uri,
        track: DjTrack,
        volumePercent: Int,
        startPositionMs: Long,
        playWhenReady: Boolean,
        generation: Long
    ) {
        try {
            val player = getOrCreatePlayerOnMain(context)
            player.stop()
            player.clearMediaItems()
            player.volume = effectiveVolumeScalar(volumePercent)
            val effectiveSpeed = if (activeIsRoomSynced) 1f else _state.value.playbackSpeed.coerceIn(0.5f, 2f)
            player.playbackParameters = PlaybackParameters(effectiveSpeed)

            val isHttp = mediaUri.scheme?.startsWith("http", ignoreCase = true) == true
            val useDiskCache = isHttp && !track.isRadio
            val mediaSourceFactory = MorganMusicCache.buildMediaSourceFactory(
                context = context,
                userAgent = USER_AGENT,
                useDiskCache = useDiskCache
            )
            val mediaSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(mediaUri))
            if (startPositionMs > 0L && !track.isRadio) {
                player.setMediaSource(mediaSource, startPositionMs)
            } else {
                player.setMediaSource(mediaSource)
            }
            player.prepare()
            player.playWhenReady = playWhenReady
        } catch (err: Throwable) {
            Log.e(TAG, "ExoPlayer setup failed for ${track.title} ($mediaUri)", err)
            handlePlaybackError(generation, err.message ?: STREAM_UNAVAILABLE_MSG)
        }
    }

    private fun extractHttpStatusCode(error: PlaybackException): Int? {
        var cause: Throwable? = error.cause
        var depth = 0
        while (cause != null && depth < 6) {
            if (cause is HttpDataSource.InvalidResponseCodeException) {
                return cause.responseCode
            }
            cause = cause.cause
            depth++
        }
        return null
    }

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val generation = activeGeneration
            if (playbackGeneration.get() != generation) return
            val track = activeTrackRef ?: return
            val player = exoPlayer ?: return

            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    if (player.playWhenReady) {
                        _state.update {
                            if (it.activeTrack == null) it
                            else it.copy(status = DjPlaybackStatus.BUFFERING, errorMessage = null)
                        }
                        onRoomStatusCallback?.invoke(DjPlaybackStatus.BUFFERING, _state.value.durationMs, null)
                    }
                }
                Player.STATE_READY -> {
                    val rawDuration = player.duration
                    val resolvedDuration = if (track.isRadio) {
                        0L
                    } else if (rawDuration > 0L && rawDuration != C.TIME_UNSET) {
                        rawDuration
                    } else {
                        if (track.durationSec > 0) track.durationSec * 1000L else _state.value.durationMs
                    }

                    val nextStatus = if (player.playWhenReady) {
                        DjPlaybackStatus.PLAYING
                    } else {
                        DjPlaybackStatus.PAUSED
                    }

                    _progress.update {
                        it.copy(
                            positionMs = player.currentPosition.coerceAtLeast(0L),
                            durationMs = resolvedDuration
                        )
                    }
                    _state.update {
                        if (it.activeTrack == null) it
                        else it.copy(
                            status = nextStatus,
                            durationMs = resolvedDuration,
                            errorMessage = null,
                            toastMessage = null
                        )
                    }
                    onRoomStatusCallback?.invoke(nextStatus, resolvedDuration, null)
                    if (!track.isRadio && player.playWhenReady) {
                        startProgressTicker(generation)
                    } else {
                        stopProgressTicker()
                    }
                }
                Player.STATE_ENDED -> {
                    stopProgressTicker()
                    val wasRoom = activeIsRoomSynced
                    val cb = onRoomStatusCallback
                    val prev = _state.value
                    if (!wasRoom && !track.isRadio) {
                        if (prev.repeatMode == RepeatMode.ONE) {
                            runCatching {
                                player.seekTo(0L)
                                player.play()
                            }
                            _progress.update { it.copy(positionMs = 0L) }
                            _state.update { it.copy(status = DjPlaybackStatus.PLAYING) }
                            startProgressTicker(generation)
                            return
                        }
                        if (prev.queue.size > 1 && playNext(allowWrap = prev.repeatMode == RepeatMode.ALL)) {
                            return
                        }
                    }
                    activeTrackRef = null
                    activeIsRoomSynced = false
                    onRoomStatusCallback = null
                    _progress.value = SoloPlaybackProgress()
                    _state.update {
                        SoloPlaybackState(
                            volume = it.volume,
                            localMuted = it.localMuted,
                            shuffleEnabled = it.shuffleEnabled,
                            repeatMode = it.repeatMode,
                            playbackSpeed = it.playbackSpeed,
                            queue = it.queue,
                            queueIndex = it.queueIndex
                        )
                    }
                    if (wasRoom) {
                        cb?.invoke(DjPlaybackStatus.IDLE, 0L, null)
                    }
                }
                Player.STATE_IDLE -> Unit
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val generation = activeGeneration
            if (playbackGeneration.get() != generation) return
            val track = activeTrackRef
            val ctx = appContext
            val httpCode = extractHttpStatusCode(error)
            Log.w(
                TAG,
                "ExoPlayer error (${error.errorCodeName}, http=$httpCode) for ${track?.title}: ${error.message}",
                error
            )

            // Recovery #1: Expired presigned B2/Supabase URL (HTTP 401/403) -> refresh URL & retry once with backoff.
            if (!activeUrlRefreshAttempted && (httpCode == 401 || httpCode == 403) &&
                track != null && ctx != null && track.sourceType == DjSourceType.VAULT
            ) {
                activeUrlRefreshAttempted = true
                val resumePos = _progress.value.positionMs.coerceAtLeast(0L)
                val shouldPlay = pendingPlayWhenReady
                ioScope.launch {
                    delay(600L)
                    val refreshed = SharedMusicRepository.refreshTrackPlaybackUrl(track)
                    if (playbackGeneration.get() != generation) return@launch
                    val freshUrl = refreshed.getOrNull()
                    if (!freshUrl.isNullOrBlank()) {
                        activeSourceUsed = freshUrl
                        withContext(Dispatchers.Main.immediate) {
                            if (playbackGeneration.get() != generation) return@withContext
                            startExoPlaybackOnMain(
                                context = ctx,
                                mediaUri = Uri.parse(freshUrl),
                                track = track.copy(streamUrl = freshUrl),
                                volumePercent = _state.value.volume,
                                startPositionMs = resumePos,
                                playWhenReady = shouldPlay,
                                generation = generation
                            )
                        }
                        return@launch
                    }
                    handlePlaybackError(generation, "Stream link expired • Tap to retry")
                }
                return
            }

            // Recovery #2: For finite tracks (Vault & Audius), evict corrupt local file cache and refetch once.
            val cacheName = track?.let { RoomDjRepository.cacheFileNameForTrack(it) }.orEmpty()
            if (!activeRetryAttempted && track != null && ctx != null && cacheName.isNotBlank() && track.streamUrl.isNotBlank()) {
                activeRetryAttempted = true
                val failedSource = activeSourceUsed
                val resumePos = _progress.value.positionMs.coerceAtLeast(0L)
                val shouldPlay = pendingPlayWhenReady
                ioScope.launch {
                    if (!failedSource.startsWith("http", ignoreCase = true)) {
                        MediaFileCache.evictNamedFile(ctx, cacheName)
                    }
                    val localFile = MediaFileCache.getOrDownloadNamedFile(
                        context = ctx,
                        fileName = cacheName,
                        rawUrl = track.streamUrl
                    )
                    if (playbackGeneration.get() != generation) return@launch
                    if (localFile != null && localFile.exists() && localFile.length() > 0L) {
                        val fileUri = Uri.fromFile(localFile)
                        activeSourceUsed = fileUri.toString()
                        withContext(Dispatchers.Main.immediate) {
                            if (playbackGeneration.get() != generation) return@withContext
                            startExoPlaybackOnMain(
                                context = ctx,
                                mediaUri = fileUri,
                                track = track,
                                volumePercent = _state.value.volume,
                                startPositionMs = resumePos,
                                playWhenReady = shouldPlay,
                                generation = generation
                            )
                        }
                    } else {
                        handlePlaybackError(generation, STREAM_UNAVAILABLE_MSG)
                    }
                }
                return
            }

            // Recovery #3: Retry original streamUrl once if a redirect-resolved URL failed.
            if (!activeRetryAttempted && track != null && ctx != null &&
                track.streamUrl.isNotBlank() &&
                !activeSourceUsed.equals(track.streamUrl, ignoreCase = true)
            ) {
                activeRetryAttempted = true
                activeSourceUsed = track.streamUrl
                startExoPlaybackOnMain(
                    context = ctx,
                    mediaUri = Uri.parse(track.streamUrl),
                    track = track,
                    volumePercent = _state.value.volume,
                    startPositionMs = _progress.value.positionMs.coerceAtLeast(0L),
                    playWhenReady = pendingPlayWhenReady,
                    generation = generation
                )
                return
            }

            handlePlaybackError(generation, STREAM_UNAVAILABLE_MSG)
        }
    }

    private fun handlePlaybackError(generation: Long, message: String) {
        if (playbackGeneration.get() != generation) return
        stopProgressTicker()
        // Keep activeTrack loaded so the UI displays an inline error chip with a Retry button!
        _state.update {
            it.copy(
                status = DjPlaybackStatus.FAILED,
                errorMessage = message,
                toastMessage = message
            )
        }
        onRoomStatusCallback?.invoke(DjPlaybackStatus.FAILED, _state.value.durationMs, message)
        mainScope.launch {
            runCatching {
                exoPlayer?.stop()
                exoPlayer?.clearMediaItems()
            }
        }
    }

    private fun startProgressTicker(generation: Long) {
        stopProgressTicker()
        progressJob = mainScope.launch {
            while (isActive) {
                delay(250L)
                if (playbackGeneration.get() != generation) break
                val player = exoPlayer ?: break
                if (player.isPlaying) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val dur = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
                    _progress.update { current ->
                        current.copy(
                            positionMs = pos,
                            durationMs = if (dur > 0L) dur else current.durationMs
                        )
                    }
                }
            }
        }
    }

    private fun stopProgressTicker() {
        progressJob?.cancel()
        progressJob = null
    }

    fun formatMillis(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1000L).toInt()
        val mins = totalSeconds / 60
        val secs = totalSeconds % 60
        return "%d:%02d".format(mins, secs)
    }
}
