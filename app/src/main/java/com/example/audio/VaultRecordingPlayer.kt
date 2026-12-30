package com.example.audio

import android.content.Context
import android.net.Uri
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.runtime.Immutable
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
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.example.data.MediaStorageService
import com.example.data.RepeatMode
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
import java.io.File
import kotlin.random.Random

@Immutable
data class VaultRecordingPlaybackState(
    val activeRecordingId: String = "",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1f,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val queueIds: List<String> = emptyList(),
    val error: String? = null
)

/**
 * Shared singleton ExoPlayer for Music Vault Game Recordings across the Music Vault column,
 * Save preview sheet, Match Detail screen, and in-chat recording bubbles.
 * - Supports Shuffle, Repeat (OFF / ALL / ONE), Playback Speed (1x / 1.25x / 1.5x / 2x),
 *   and Queue / Prev / Next navigation.
 * - Plays local `file://` / on-device recordings directly via [DefaultDataSource].
 * - Streams remote `http(s)://` recordings via [SimpleCache] (256 MB LRU) + HTTP Range.
 * - Retries once with a fresh presigned URL on remote HTTP 401/403.
 */
@OptIn(UnstableApi::class)
object VaultRecordingPlayer {
    private const val TAG = "VaultRecordingPlayer"
    private const val CACHE_BYTES = 256L * 1024L * 1024L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val storageService by lazy { MediaStorageService() }

    private val _state = MutableStateFlow(VaultRecordingPlaybackState())
    val state: StateFlow<VaultRecordingPlaybackState> = _state.asStateFlow()

    @Volatile
    private var appContextRef: Context? = null

    @Volatile
    private var exoPlayer: ExoPlayer? = null

    @Volatile
    private var simpleCache: SimpleCache? = null

    @Volatile
    private var localMediaSourceFactory: ProgressiveMediaSource.Factory? = null

    @Volatile
    private var remoteMediaSourceFactory: ProgressiveMediaSource.Factory? = null

    @Volatile
    private var currentItem: VaultRecordingItem? = null

    @Volatile
    private var queueItems: List<VaultRecordingItem> = emptyList()

    @Volatile
    private var currentPreviewPath: String = ""

    @Volatile
    private var retriedRefreshForId: String = ""

    private var tickerJob: Job? = null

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

    private fun ensurePlayer(context: Context): ExoPlayer {
        appContextRef = context.applicationContext
        exoPlayer?.let { return it }
        val appCtx = context.applicationContext
        val cache = simpleCache ?: synchronized(this) {
            simpleCache ?: SimpleCache(
                File(appCtx.cacheDir, "vault_recordings_cache").apply { mkdirs() },
                LeastRecentlyUsedCacheEvictor(CACHE_BYTES),
                StandaloneDatabaseProvider(appCtx)
            ).also { simpleCache = it }
        }
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(25_000)
        val cacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(httpFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        localMediaSourceFactory = ProgressiveMediaSource.Factory(DefaultDataSource.Factory(appCtx))
        remoteMediaSourceFactory = ProgressiveMediaSource.Factory(cacheDataSourceFactory)

        val player = ExoPlayer.Builder(appCtx).build()
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                _state.update {
                    it.copy(
                        isBuffering = playbackState == Player.STATE_BUFFERING,
                        durationMs = player.duration.takeIf { d -> d > 0L } ?: it.durationMs,
                        isPlaying = if (playbackState == Player.STATE_ENDED) false else player.isPlaying
                    )
                }
                if (playbackState == Player.STATE_ENDED) {
                    val snapshot = _state.value
                    val ctx = appContextRef
                    if (currentItem != null && snapshot.repeatMode == RepeatMode.ONE) {
                        player.seekTo(0L)
                        player.play()
                        _state.update { it.copy(positionMs = 0L, isPlaying = true) }
                        return
                    }
                    if (currentItem != null && ctx != null && queueItems.size > 1 && advanceQueueLocked(ctx, allowWrap = snapshot.repeatMode == RepeatMode.ALL)) {
                        return
                    }
                    player.seekTo(0L)
                    player.pause()
                    _state.update { it.copy(positionMs = 0L, isPlaying = false) }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(isPlaying = isPlaying) }
                if (isPlaying) startTicker(player) else stopTicker()
            }

            override fun onPlayerError(error: PlaybackException) {
                val httpStatus = extractHttpStatusCode(error)
                Log.w(TAG, "VaultRecordingPlayer error: ${error.errorCodeName} http=$httpStatus ${error.message}")
                val item = currentItem
                val isAuthExpiry = httpStatus == 401 || httpStatus == 403
                val remoteUrl = item?.effectiveRemoteUrl.orEmpty()
                val isRemote = item != null &&
                    !item.hasLocalCopy &&
                    remoteUrl.startsWith("https://", ignoreCase = true)
                if (isRemote && isAuthExpiry && item != null && retriedRefreshForId != item.id) {
                    retriedRefreshForId = item.id
                    scope.launch {
                        val refreshed = storageService.refreshVaultDownloadUrl(
                            objectPath = item.storageKey.ifBlank { item.storagePath },
                            storageProvider = item.storageProvider,
                            currentUrl = remoteUrl
                        )
                        refreshed.onSuccess { freshUrl ->
                            val updated = item.copy(audioUrl = freshUrl, remoteUrl = freshUrl)
                            currentItem = updated
                            playInternal(appCtx, updated, freshUrl, isLocalUri = false)
                        }.onFailure {
                            _state.update {
                                it.copy(isPlaying = false, isBuffering = false, error = "Playback failed. Tap to retry.")
                            }
                        }
                    }
                } else {
                    val msg = when {
                        item == null -> "Could not play preview."
                        item.hasLocalCopy && item.hasRemoteCopy -> "Local file missing • Re-download"
                        item.hasLocalCopy -> "Could not play local recording."
                        isAuthExpiry -> "Link expired. Tap to retry."
                        else -> "Could not stream recording."
                    }
                    _state.update {
                        it.copy(isPlaying = false, isBuffering = false, error = msg)
                    }
                }
            }
        })
        exoPlayer = player
        return player
    }

    fun setQueue(items: List<VaultRecordingItem>) {
        queueItems = items
        _state.update { it.copy(queueIds = items.map { rec -> rec.id }) }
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

    fun playNext(context: Context): Boolean = advanceQueueLocked(context.applicationContext, allowWrap = true)

    fun playPrevious(context: Context): Boolean {
        val items = queueItems
        if (items.isEmpty()) return false
        val player = exoPlayer
        if (player != null && player.currentPosition > 3_000L) {
            player.seekTo(0L)
            _state.update { it.copy(positionMs = 0L) }
            return true
        }
        val activeId = _state.value.activeRecordingId
        val idx = items.indexOfFirst { it.id == activeId }
        val prevIdx = if (idx <= 0) items.lastIndex else idx - 1
        startItem(context.applicationContext, items[prevIdx])
        return true
    }

    private fun advanceQueueLocked(context: Context, allowWrap: Boolean): Boolean {
        val items = queueItems
        if (items.isEmpty()) return false
        val activeId = _state.value.activeRecordingId
        val idx = items.indexOfFirst { it.id == activeId }
        val nextItem = if (_state.value.shuffleEnabled && items.size > 1) {
            val candidates = items.filter { it.id != activeId }
            candidates[Random.nextInt(candidates.size)]
        } else {
            val nextIdx = idx + 1
            when {
                idx < 0 -> items.first()
                nextIdx < items.size -> items[nextIdx]
                allowWrap -> items.first()
                else -> return false
            }
        }
        startItem(context, nextItem)
        return true
    }

    fun togglePlay(context: Context, item: VaultRecordingItem, queue: List<VaultRecordingItem>? = null) {
        if (queue != null) {
            setQueue(queue)
        }
        val current = _state.value
        val player = ensurePlayer(context)
        if (current.activeRecordingId == item.id &&
            currentItem?.id == item.id &&
            current.error == null &&
            player.playbackState != Player.STATE_IDLE
        ) {
            if (player.isPlaying) {
                player.pause()
            } else {
                if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
                player.play()
            }
            return
        }
        startItem(context.applicationContext, item)
    }

    private fun startItem(context: Context, item: VaultRecordingItem) {
        val localFile = VaultRecordingRepository.resolveLocalFile(item)
        val hasExistingLocal = localFile != null && localFile.exists() && localFile.length() > 0L
        val remoteUrl = item.effectiveRemoteUrl

        val resolvedUriString: String
        val isLocalUri: Boolean
        if (hasExistingLocal) {
            resolvedUriString = Uri.fromFile(localFile).toString()
            isLocalUri = true
        } else if (remoteUrl.isNotBlank()) {
            resolvedUriString = remoteUrl
            isLocalUri = false
        } else {
            val msg = if (item.syncStateEnum == RecordingSyncState.UPLOADING) {
                "Recording still processing…"
            } else {
                "Local file missing"
            }
            _state.update {
                it.copy(
                    activeRecordingId = item.id,
                    isPlaying = false,
                    isBuffering = false,
                    error = msg
                )
            }
            return
        }

        currentItem = item
        currentPreviewPath = ""
        retriedRefreshForId = ""
        playInternal(context, item, resolvedUriString, isLocalUri = isLocalUri)
    }

    fun playLocalPreview(context: Context, localPath: String, id: String = "local_preview") {
        val file = File(localPath)
        if (!file.exists() || file.length() <= 0L) {
            _state.update {
                it.copy(
                    activeRecordingId = id,
                    isPlaying = false,
                    isBuffering = false,
                    error = "Recording file is empty or missing."
                )
            }
            return
        }
        val player = ensurePlayer(context)
        val current = _state.value
        if (current.activeRecordingId == id &&
            currentPreviewPath == file.absolutePath &&
            current.error == null &&
            player.playbackState != Player.STATE_IDLE
        ) {
            if (player.isPlaying) {
                player.pause()
            } else {
                if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
                player.play()
            }
            return
        }
        currentItem = null
        currentPreviewPath = file.absolutePath
        retriedRefreshForId = ""
        val sourceFactory = localMediaSourceFactory
            ?: ProgressiveMediaSource.Factory(DefaultDataSource.Factory(context.applicationContext)).also {
                localMediaSourceFactory = it
            }
        _state.update {
            it.copy(
                activeRecordingId = id,
                isBuffering = true,
                isPlaying = false,
                positionMs = 0L,
                durationMs = 0L,
                speed = 1f,
                error = null
            )
        }
        player.playbackParameters = PlaybackParameters(1f)
        player.setMediaSource(sourceFactory.createMediaSource(MediaItem.fromUri(Uri.fromFile(file))))
        player.prepare()
        player.play()
    }

    private fun playInternal(context: Context, item: VaultRecordingItem, uriString: String, isLocalUri: Boolean) {
        val player = ensurePlayer(context)
        val factory = if (isLocalUri) {
            localMediaSourceFactory
                ?: ProgressiveMediaSource.Factory(DefaultDataSource.Factory(context.applicationContext)).also {
                    localMediaSourceFactory = it
                }
        } else {
            remoteMediaSourceFactory
                ?: ProgressiveMediaSource.Factory(DefaultDataSource.Factory(context.applicationContext)).also {
                    remoteMediaSourceFactory = it
                }
        }
        val snapshot = _state.value
        _state.value = snapshot.copy(
            activeRecordingId = item.id,
            isPlaying = false,
            isBuffering = true,
            positionMs = 0L,
            durationMs = item.durationMs,
            error = null
        )
        player.setMediaSource(factory.createMediaSource(MediaItem.fromUri(Uri.parse(uriString))))
        player.playbackParameters = PlaybackParameters(snapshot.speed)
        player.prepare()
        player.play()
    }

    fun seekTo(recordingId: String, positionMs: Long) {
        if (_state.value.activeRecordingId != recordingId) return
        val player = exoPlayer ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        player.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
    }

    fun setSpeed(speed: Float): Float {
        val clamped = speed.coerceIn(0.5f, 2f)
        exoPlayer?.playbackParameters = PlaybackParameters(clamped)
        _state.update { it.copy(speed = clamped) }
        return clamped
    }

    fun cycleSpeed(): Float {
        val cur = _state.value.speed
        val next = when {
            cur < 1.1f -> 1.25f
            cur < 1.35f -> 1.5f
            cur < 1.75f -> 2f
            else -> 1f
        }
        return setSpeed(next)
    }

    fun stop() {
        stopTicker()
        exoPlayer?.pause()
        _state.update { it.copy(isPlaying = false, isBuffering = false) }
    }

    fun stopIfPlaying(recordingId: String) {
        if (_state.value.activeRecordingId != recordingId) return
        stopTicker()
        exoPlayer?.stop()
        currentItem = null
        currentPreviewPath = ""
        _state.update {
            VaultRecordingPlaybackState(
                speed = it.speed,
                shuffleEnabled = it.shuffleEnabled,
                repeatMode = it.repeatMode,
                queueIds = it.queueIds
            )
        }
    }

    /**
     * Releases the singleton ExoPlayer and backing SimpleCache cleanly. Safe to call from any thread;
     * subsequent calls to [togglePlay] or [playLocalPreview] reinitialize lazily.
     */
    fun release() {
        stopTicker()
        currentItem = null
        queueItems = emptyList()
        currentPreviewPath = ""
        retriedRefreshForId = ""
        _state.value = VaultRecordingPlaybackState()
        val doRelease = {
            runCatching {
                exoPlayer?.stop()
                exoPlayer?.clearMediaItems()
                exoPlayer?.release()
            }
            exoPlayer = null
            localMediaSourceFactory = null
            remoteMediaSourceFactory = null
            synchronized(this) {
                runCatching { simpleCache?.release() }
                simpleCache = null
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            doRelease()
        } else {
            scope.launch { doRelease() }
        }
    }

    private fun startTicker(player: ExoPlayer) {
        stopTicker()
        tickerJob = scope.launch {
            while (isActive && player.isPlaying) {
                _state.update {
                    it.copy(
                        positionMs = player.currentPosition.coerceAtLeast(0L),
                        durationMs = player.duration.takeIf { d -> d > 0L } ?: it.durationMs
                    )
                }
                delay(250L)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }
}
