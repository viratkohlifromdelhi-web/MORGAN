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
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.example.data.MediaStorageService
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

@Immutable
data class VaultRecordingPlaybackState(
    val activeRecordingId: String = "",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1f,
    val error: String? = null
)

/**
 * Shared singleton ExoPlayer for HQ Game Recordings across the Music Vault column,
 * Match Detail screen, and in-chat recording bubbles.
 * - Uses [SimpleCache] (256 MB LRU) + HTTP Range streaming via [DefaultHttpDataSource].
 * - Auto-pauses any previously playing recording when a new one starts.
 * - Automatically retries once with a fresh presigned URL on HTTP 401/403.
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
    private var exoPlayer: ExoPlayer? = null

    @Volatile
    private var simpleCache: SimpleCache? = null

    @Volatile
    private var currentItem: VaultRecordingItem? = null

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

        val player = ExoPlayer.Builder(appCtx)
            .setMediaSourceFactory(ProgressiveMediaSource.Factory(cacheDataSourceFactory))
            .build()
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
                if (isAuthExpiry && item != null && retriedRefreshForId != item.id &&
                    item.audioUrl.startsWith("https://", ignoreCase = true)
                ) {
                    retriedRefreshForId = item.id
                    scope.launch {
                        val refreshed = storageService.refreshVaultDownloadUrl(
                            objectPath = item.storagePath,
                            storageProvider = item.storageProvider,
                            currentUrl = item.audioUrl
                        )
                        refreshed.onSuccess { freshUrl ->
                            val updated = item.copy(audioUrl = freshUrl)
                            currentItem = updated
                            playInternal(appCtx, updated, freshUrl)
                        }.onFailure {
                            _state.update {
                                it.copy(isPlaying = false, isBuffering = false, error = "Playback failed. Tap to retry.")
                            }
                        }
                    }
                } else {
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            isBuffering = false,
                            error = if (isAuthExpiry) "Link expired. Tap to retry." else "Could not stream recording."
                        )
                    }
                }
            }
        })
        exoPlayer = player
        return player
    }

    fun togglePlay(context: Context, item: VaultRecordingItem) {
        val url = item.audioUrl.trim()
        if (url.isBlank()) {
            _state.update { it.copy(activeRecordingId = item.id, error = "Upload still finishing…") }
            return
        }
        val current = _state.value
        val player = ensurePlayer(context)
        if (current.activeRecordingId == item.id && currentItem?.id == item.id) {
            if (player.isPlaying) {
                player.pause()
            } else {
                player.play()
            }
            return
        }
        currentItem = item
        retriedRefreshForId = ""
        playInternal(context.applicationContext, item, url)
    }

    fun playLocalPreview(context: Context, localPath: String, id: String = "local_preview") {
        val file = File(localPath)
        if (!file.exists()) return
        val player = ensurePlayer(context)
        if (_state.value.activeRecordingId == id && player.isPlaying) {
            player.pause()
            return
        }
        currentItem = null
        retriedRefreshForId = ""
        _state.value = VaultRecordingPlaybackState(
            activeRecordingId = id,
            isBuffering = true,
            isPlaying = false,
            speed = 1f
        )
        player.playbackParameters = PlaybackParameters(1f)
        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
        player.prepare()
        player.play()
    }

    private fun playInternal(context: Context, item: VaultRecordingItem, url: String) {
        val player = ensurePlayer(context)
        _state.value = VaultRecordingPlaybackState(
            activeRecordingId = item.id,
            isPlaying = false,
            isBuffering = true,
            positionMs = 0L,
            durationMs = item.durationMs,
            speed = _state.value.speed,
            error = null
        )
        player.setMediaItem(MediaItem.fromUri(url))
        player.playbackParameters = PlaybackParameters(_state.value.speed)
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

    fun cycleSpeed(): Float {
        val next = when (_state.value.speed) {
            1f -> 1.5f
            1.5f -> 2f
            else -> 1f
        }
        exoPlayer?.playbackParameters = PlaybackParameters(next)
        _state.update { it.copy(speed = next) }
        return next
    }

    fun stop() {
        stopTicker()
        exoPlayer?.pause()
        _state.update { it.copy(isPlaying = false, isBuffering = false) }
    }

    /**
     * Releases the singleton ExoPlayer and backing SimpleCache cleanly. Safe to call from any thread;
     * subsequent calls to [togglePlay] or [playLocalPreview] reinitialize lazily.
     */
    fun release() {
        stopTicker()
        currentItem = null
        retriedRefreshForId = ""
        _state.value = VaultRecordingPlaybackState()
        val doRelease = {
            runCatching {
                exoPlayer?.stop()
                exoPlayer?.clearMediaItems()
                exoPlayer?.release()
            }
            exoPlayer = null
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
