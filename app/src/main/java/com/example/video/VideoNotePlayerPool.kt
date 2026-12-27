package com.example.video

import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import android.util.Log
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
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
import kotlinx.coroutines.launch

/**
 * Bounded LRU pool of at most **2 active ExoPlayer decoders** for inline circular Video Notes.
 *
 * - Shares Morgan's existing `150 MB` `SimpleCache` (`MorganMusicCache.getCache(context)`) so
 *   looping notes never re-download bytes over 4G.
 * - Supports HTTP 401/403 expired URL refresh once via [MediaStorageService].
 * - Respects Android's Data Saver (`restrictBackgroundStatus`) by exposing [isDataSaverEnabled].
 * - Releases the least-recently-used decoder immediately when a 3rd bubble enters view.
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
        var refreshedOnce: Boolean = false
    )

    private val lruSlots = LinkedHashMap<String, Slot>(MAX_DECODERS + 1, 0.75f, true)

    private val _expandedMessageId = MutableStateFlow<String?>(null)
    val expandedMessageId: StateFlow<String?> = _expandedMessageId.asStateFlow()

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
                existing.player.setMediaItem(MediaItem.fromUri(Uri.parse(url)))
                existing.player.prepare()
            }
            if (existing.textureView !== textureView) {
                existing.textureView = textureView
                existing.player.setVideoTextureView(textureView)
            }
            existing.player.volume = if (isExpanded) 1f else 0f
            existing.player.repeatMode = Player.REPEAT_MODE_ONE
            existing.player.playWhenReady = isExpanded || playMutedAuto
            return existing.player
        }

        // Evict LRU slot when hitting the 2-decoder cap
        while (lruSlots.size >= MAX_DECODERS) {
            val eldestKey = lruSlots.entries.firstOrNull()?.key ?: break
            if (eldestKey == _expandedMessageId.value && lruSlots.size > 1) {
                // Keep the expanded bubble alive and evict the other slot
                val otherKey = lruSlots.keys.firstOrNull { it != eldestKey } ?: break
                evict(otherKey)
            } else {
                evict(eldestKey)
            }
        }

        val mediaSourceFactory = buildCachedMediaSourceFactory(appCtx)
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

        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                Log.w(TAG, "VideoNote playback error ($messageId): ${error.errorCodeName}")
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
    }

    private fun evict(messageId: String) {
        val slot = lruSlots.remove(messageId) ?: return
        runCatching {
            slot.player.clearVideoTextureView(slot.textureView)
            slot.player.stop()
            slot.player.release()
        }
        slot.textureView = null
    }

    private fun buildCachedMediaSourceFactory(context: Context): DefaultMediaSourceFactory {
        val cache = MorganMusicCache.getCache(context)
        val upstream = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)
        val dataSourceFactory: DataSource.Factory = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        return DefaultMediaSourceFactory(dataSourceFactory)
    }
}
