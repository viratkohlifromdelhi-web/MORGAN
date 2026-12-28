package com.example.video

import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.net.ConnectivityManager
import android.net.Uri
import android.util.Log
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.runtime.Immutable
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.example.data.MediaStorageService
import com.example.data.MorganMusicCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class VideoNotePlaybackUiState(
    val isBuffering: Boolean = true,
    val hasFirstFrame: Boolean = false,
    val hasError: Boolean = false
)

/**
 * Bounded LRU pool of at most **2 active ExoPlayer decoders** for inline circular Video Notes.
 *
 * - Routes `file://` and `content://` URIs directly through [DefaultDataSource] so newly recorded
 *   optimistic Video Notes play immediately without HTTP errors.
 * - Routes `http(s)://` URIs through Morgan's `150 MB` `SimpleCache` (`MorganMusicCache`).
 * - Applies a center-crop [Matrix] transform on `TextureView` so 4:3 / 16:9 clips fill the circle
 *   smoothly with zero stretching or jitter.
 * - Exposes [playbackStates] so bubbles fade out their poster strictly after the first real frame.
 */
@OptIn(UnstableApi::class)
object VideoNotePlayerPool {
    private const val TAG = "VideoNotePlayerPool"
    private const val MAX_DECODERS = 2

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val storageService = MediaStorageService()

    private class Slot(
        val messageId: String,
        val player: ExoPlayer,
        var sourceUrl: String,
        var storageKey: String,
        var textureView: TextureView? = null,
        var refreshedOnce: Boolean = false,
        var videoWidth: Int = 0,
        var videoHeight: Int = 0
    )

    private val lruSlots = LinkedHashMap<String, Slot>(MAX_DECODERS + 1, 0.75f, true)

    private val _expandedMessageId = MutableStateFlow<String?>(null)
    val expandedMessageId: StateFlow<String?> = _expandedMessageId.asStateFlow()

    private val _playbackStates = MutableStateFlow<Map<String, VideoNotePlaybackUiState>>(emptyMap())
    val playbackStates: StateFlow<Map<String, VideoNotePlaybackUiState>> = _playbackStates.asStateFlow()

    fun hasActiveSlots(): Boolean = lruSlots.isNotEmpty()

    fun isDataSaverEnabled(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        cm != null && cm.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
    }.getOrDefault(false)

    fun setExpandedMessage(messageId: String?) {
        val prev = _expandedMessageId.value
        if (prev == messageId) return
        _expandedMessageId.value = messageId
        if (prev != null) {
            lruSlots[prev]?.player?.let { p ->
                p.volume = 0f
            }
        }
        if (messageId != null) {
            lruSlots[messageId]?.player?.let { p ->
                p.seekTo(0L)
                p.volume = 1f
                p.playWhenReady = true
            }
        }
    }

    fun acquireAndBind(
        context: Context,
        messageId: String,
        url: String,
        storageKey: String?,
        textureView: TextureView,
        playMutedAuto: Boolean,
        isExpanded: Boolean
    ): ExoPlayer? {
        if (messageId.isBlank() || url.isBlank()) return null
        val appCtx = context.applicationContext

        val existing = lruSlots[messageId]
        if (existing != null) {
            if (existing.sourceUrl != url) {
                existing.sourceUrl = url
                existing.refreshedOnce = false
                existing.videoWidth = 0
                existing.videoHeight = 0
                updateUiState(messageId) { VideoNotePlaybackUiState(isBuffering = true, hasFirstFrame = false, hasError = false) }
                existing.player.setMediaSourceFactorySafe(appCtx, url)
            }
            if (existing.textureView !== textureView) {
                existing.textureView = textureView
                installCropListener(textureView, existing)
                existing.player.setVideoTextureView(textureView)
            }
            applyCenterCropTransform(textureView, existing.videoWidth, existing.videoHeight)
            val targetVol = if (isExpanded) 1f else 0f
            if (existing.player.volume != targetVol) existing.player.volume = targetVol
            existing.player.repeatMode = Player.REPEAT_MODE_ONE
            val targetPlay = isExpanded || playMutedAuto
            if (existing.player.playWhenReady != targetPlay) existing.player.playWhenReady = targetPlay
            return existing.player
        }

        // Evict LRU slot when hitting the 2-decoder cap
        while (lruSlots.size >= MAX_DECODERS) {
            val eldestKey = lruSlots.entries.firstOrNull()?.key ?: break
            if (eldestKey == _expandedMessageId.value && lruSlots.size > 1) {
                val otherKey = lruSlots.keys.firstOrNull { it != eldestKey } ?: break
                evict(otherKey)
            } else {
                evict(eldestKey)
            }
        }

        val mediaSourceFactory = buildMediaSourceFactory(appCtx, url)
        val player = ExoPlayer.Builder(appCtx)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
        val slot = Slot(
            messageId = messageId,
            player = player,
            sourceUrl = url,
            storageKey = storageKey.orEmpty(),
            textureView = textureView
        )
        updateUiState(messageId) { VideoNotePlaybackUiState(isBuffering = true, hasFirstFrame = false, hasError = false) }
        installCropListener(textureView, slot)

        player.addListener(object : Player.Listener {
            override fun onRenderedFirstFrame() {
                updateUiState(messageId) {
                    it.copy(isBuffering = false, hasFirstFrame = true, hasError = false)
                }
                slot.textureView?.let { tv ->
                    applyCenterCropTransform(tv, slot.videoWidth, slot.videoHeight)
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    slot.videoWidth = videoSize.width
                    slot.videoHeight = videoSize.height
                    slot.textureView?.let { tv ->
                        applyCenterCropTransform(tv, videoSize.width, videoSize.height)
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> updateUiState(messageId) { it.copy(isBuffering = true) }
                    Player.STATE_READY -> updateUiState(messageId) { it.copy(isBuffering = false, hasError = false) }
                    Player.STATE_ENDED -> updateUiState(messageId) { it.copy(isBuffering = false) }
                    else -> Unit
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.w(TAG, "VideoNote playback error ($messageId): ${error.errorCodeName} - ${error.message}")
                updateUiState(messageId) { it.copy(isBuffering = false, hasError = true) }
                val isAuth = error.message?.contains("401") == true ||
                    error.message?.contains("403") == true ||
                    error.cause?.message?.contains("403") == true ||
                    error.cause?.message?.contains("401") == true
                if (isAuth && !slot.refreshedOnce && slot.sourceUrl.startsWith("http")) {
                    slot.refreshedOnce = true
                    scope.launch {
                        val refreshed = storageService.refreshMediaDownloadUrl(
                            objectPath = slot.storageKey,
                            storageProvider = if (slot.sourceUrl.contains("supabase")) "supabase" else "b2",
                            currentUrl = slot.sourceUrl
                        )
                        refreshed.getOrNull()?.let { freshUrl ->
                            if (lruSlots[messageId] === slot) {
                                slot.sourceUrl = freshUrl
                                updateUiState(messageId) {
                                    VideoNotePlaybackUiState(isBuffering = true, hasFirstFrame = false, hasError = false)
                                }
                                slot.player.setMediaItem(MediaItem.fromUri(Uri.parse(freshUrl)))
                                slot.player.prepare()
                                slot.player.playWhenReady = true
                            }
                        }
                    }
                }
            }
        })

        player.repeatMode = Player.REPEAT_MODE_ONE
        player.volume = if (isExpanded) 1f else 0f
        player.setVideoTextureView(textureView)
        player.setMediaItem(MediaItem.fromUri(Uri.parse(url)))
        player.prepare()
        player.playWhenReady = isExpanded || playMutedAuto
        lruSlots[messageId] = slot
        return player
    }

    fun getPlayer(messageId: String): ExoPlayer? = lruSlots[messageId]?.player

    fun releaseForMessage(messageId: String) {
        evict(messageId)
        if (_expandedMessageId.value == messageId) {
            _expandedMessageId.value = null
        }
    }

    fun trimOutside(visibleIds: Set<String>) {
        if (lruSlots.isEmpty()) return
        val toRemove = lruSlots.keys.filter { it !in visibleIds && it != _expandedMessageId.value }
        toRemove.forEach { evict(it) }
    }

    fun releaseAll() {
        val keys = lruSlots.keys.toList()
        keys.forEach { evict(it) }
        _expandedMessageId.value = null
        _playbackStates.value = emptyMap()
    }

    private fun evict(messageId: String) {
        val slot = lruSlots.remove(messageId) ?: return
        runCatching {
            slot.textureView?.surfaceTextureListener = null
            slot.player.clearVideoTextureView(slot.textureView)
            slot.player.stop()
            slot.player.release()
        }
        slot.textureView = null
        _playbackStates.update { it - messageId }
    }

    private fun updateUiState(messageId: String, transform: (VideoNotePlaybackUiState) -> VideoNotePlaybackUiState) {
        _playbackStates.update { map ->
            val current = map[messageId] ?: VideoNotePlaybackUiState()
            val updated = transform(current)
            if (updated == current) map else map + (messageId to updated)
        }
    }

    private fun installCropListener(textureView: TextureView, slot: Slot) {
        textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                applyCenterCropTransform(textureView, slot.videoWidth, slot.videoHeight)
            }

            override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                applyCenterCropTransform(textureView, slot.videoWidth, slot.videoHeight)
            }

            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean = true

            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
        }
    }

    private fun applyCenterCropTransform(textureView: TextureView, videoW: Int, videoH: Int) {
        val viewW = textureView.width.toFloat()
        val viewH = textureView.height.toFloat()
        if (viewW <= 0f || viewH <= 0f || videoW <= 0 || videoH <= 0) return

        val videoAspect = videoW.toFloat() / videoH.toFloat()
        val viewAspect = viewW / viewH
        val scaleX: Float
        val scaleY: Float
        if (videoAspect > viewAspect) {
            scaleX = videoAspect / viewAspect
            scaleY = 1f
        } else {
            scaleX = 1f
            scaleY = viewAspect / videoAspect
        }
        val matrix = Matrix()
        matrix.setScale(scaleX, scaleY, viewW / 2f, viewH / 2f)
        textureView.setTransform(matrix)
    }

    private fun ExoPlayer.setMediaSourceFactorySafe(context: Context, url: String) {
        val factory = buildMediaSourceFactory(context, url)
        setMediaSource(factory.createMediaSource(MediaItem.fromUri(Uri.parse(url))))
        prepare()
    }

    private fun buildMediaSourceFactory(context: Context, url: String): DefaultMediaSourceFactory {
        val isLocal = url.startsWith("file://") || url.startsWith("content://") || url.startsWith("/")
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)
        val defaultFactory = DefaultDataSource.Factory(context, httpFactory)
        if (isLocal) {
            return DefaultMediaSourceFactory(defaultFactory)
        }
        val cache = MorganMusicCache.getCache(context)
        val cachedFactory: DataSource.Factory = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(defaultFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        return DefaultMediaSourceFactory(cachedFactory)
    }
}
