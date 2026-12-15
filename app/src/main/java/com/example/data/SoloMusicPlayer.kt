package com.example.data

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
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

/**
 * Low-frequency reactive playback state for Mode B (Solo Listening) outside an active Agora voice room.
 * Intentionally excludes high-frequency playback position ticks (isolated in [SoloPlaybackProgress])
 * so observing screens and game boards NEVER recompose during playback.
 */
data class SoloPlaybackState(
    val activeTrack: DjTrack? = null,
    val status: DjPlaybackStatus = DjPlaybackStatus.IDLE,
    val durationMs: Long = 0L,
    val volume: Int = 75,
    val toastMessage: String? = null
) {
    val isActive: Boolean
        get() = activeTrack != null && (
            status == DjPlaybackStatus.BUFFERING ||
                status == DjPlaybackStatus.PLAYING ||
                status == DjPlaybackStatus.PAUSED
            )

    val isPlaying: Boolean
        get() = status == DjPlaybackStatus.PLAYING

    val isBuffering: Boolean
        get() = status == DjPlaybackStatus.BUFFERING

    val isSeekable: Boolean
        get() = activeTrack != null && !activeTrack.isRadio && durationMs > 0L
}

/**
 * High-frequency playback position state strictly isolated from [SoloPlaybackState].
 * Collected ONLY inside the DJ Deck seek bar and mini-player time label so game boards,
 * headers, and chat lists suffer zero recompositions from seek progress updates.
 */
data class SoloPlaybackProgress(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

/**
 * Lightweight, dependency-free Solo Music Player backed by Android [MediaPlayer] on [Dispatchers.IO].
 *
 * - Uses `AudioAttributes.USAGE_MEDIA` + `CONTENT_TYPE_MUSIC` WITHOUT requesting exclusive audio focus,
 *   ensuring game `SoundPool` SFX (dice rolls, piece moves, captures) play cleanly without stuttering.
 * - Automatically yields via [stop] whenever [VoiceCallManager.joinChannel] connects to Agora Voice
 *   so solo playback never clashes with live room voice or Room DJ mixing.
 */
object SoloMusicPlayer {
    private const val TAG = "SoloMusicPlayer"
    private const val STREAM_UNAVAILABLE_MSG = "Stream unavailable — try another station or track"

    private val playerLock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var mediaPlayer: MediaPlayer? = null

    @Volatile
    private var playbackGeneration: Long = 0L

    @Volatile
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(SoloPlaybackState())
    val state: StateFlow<SoloPlaybackState> = _state.asStateFlow()

    private val _progress = MutableStateFlow(SoloPlaybackProgress())
    val progress: StateFlow<SoloPlaybackProgress> = _progress.asStateFlow()

    fun clearToast() {
        _state.update { it.copy(toastMessage = null) }
    }

    /**
     * Plays a Community Music Vault `.mp3` track in Solo Listening mode.
     * Uses locally cached `MediaFileCache` disk file when available, otherwise streams directly
     * while prefetching to disk in the background and incrementing Firestore `playCount`.
     */
    fun playVaultTrack(context: Context, track: SharedTrack) {
        val appCtx = context.applicationContext
        val cacheName = SharedMusicRepository.cacheFileName(track.id)
        val cachedFile = MediaFileCache.getNamedFile(appCtx, cacheName)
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

        scope.launch {
            SharedMusicRepository.incrementPlayCount(track.id)
        }
    }

    /**
     * Plays any [DjTrack] (Vault MP3, Live Radio, or Audius On-Demand) in Solo Listening mode.
     */
    fun playTrack(
        track: DjTrack,
        sourcePathOverride: String? = null
    ) {
        val source = sourcePathOverride?.takeIf { it.isNotBlank() } ?: track.streamUrl
        if (source.isBlank()) {
            _state.update { it.copy(toastMessage = STREAM_UNAVAILABLE_MSG) }
            return
        }

        val currentVol = _state.value.volume.coerceIn(0, 100)
        val generation: Long
        synchronized(playerLock) {
            playbackGeneration += 1L
            generation = playbackGeneration
            releasePlayerLocked()
        }
        stopProgressTicker()

        val initialDurationMs = if (!track.isRadio && track.durationSec > 0) {
            track.durationSec * 1000L
        } else {
            0L
        }

        _progress.value = SoloPlaybackProgress(positionMs = 0L, durationMs = initialDurationMs)
        _state.value = SoloPlaybackState(
            activeTrack = track,
            status = DjPlaybackStatus.BUFFERING,
            durationMs = initialDurationMs,
            volume = currentVol,
            toastMessage = null
        )

        scope.launch {
            try {
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    val scalar = (currentVol / 100f).coerceIn(0f, 1f)
                    setVolume(scalar, scalar)
                    setDataSource(source)

                    setOnPreparedListener { mp ->
                        val shouldStart = synchronized(playerLock) {
                            generation == playbackGeneration && mediaPlayer === mp
                        }
                        if (!shouldStart) {
                            runCatching { mp.release() }
                            return@setOnPreparedListener
                        }
                        val resolvedDuration = if (track.isRadio) {
                            0L
                        } else {
                            runCatching { mp.duration.toLong() }
                                .getOrDefault(0L)
                                .takeIf { it > 0L }
                                ?: initialDurationMs
                        }
                        runCatching {
                            val vol = (_state.value.volume / 100f).coerceIn(0f, 1f)
                            mp.setVolume(vol, vol)
                            mp.start()
                        }.onSuccess {
                            _progress.value = SoloPlaybackProgress(
                                positionMs = 0L,
                                durationMs = resolvedDuration
                            )
                            _state.update {
                                it.copy(
                                    status = DjPlaybackStatus.PLAYING,
                                    durationMs = resolvedDuration,
                                    toastMessage = null
                                )
                            }
                            if (!track.isRadio) {
                                startProgressTicker(generation)
                            }
                        }.onFailure { err ->
                            Log.e(TAG, "Solo MediaPlayer start failed for ${track.title}", err)
                            handlePlaybackError(generation)
                        }
                    }

                    setOnCompletionListener { mp ->
                        val isCurrent = synchronized(playerLock) {
                            generation == playbackGeneration && mediaPlayer === mp
                        }
                        if (!isCurrent) return@setOnCompletionListener
                        stopProgressTicker()
                        synchronized(playerLock) {
                            releasePlayerLocked()
                        }
                        _progress.value = SoloPlaybackProgress()
                        _state.update {
                            SoloPlaybackState(volume = it.volume)
                        }
                    }

                    setOnErrorListener { mp, what, extra ->
                        Log.w(TAG, "Solo MediaPlayer error what=$what extra=$extra for ${track.title}")
                        val isCurrent = synchronized(playerLock) {
                            generation == playbackGeneration && mediaPlayer === mp
                        }
                        if (isCurrent) {
                            handlePlaybackError(generation)
                        } else {
                            runCatching { mp.release() }
                        }
                        true
                    }
                }

                val attached = synchronized(playerLock) {
                    if (generation == playbackGeneration) {
                        mediaPlayer = player
                        true
                    } else {
                        false
                    }
                }
                if (!attached) {
                    runCatching { player.release() }
                    return@launch
                }

                player.prepareAsync()
            } catch (err: Throwable) {
                Log.e(TAG, "Solo MediaPlayer setup failed for $source", err)
                handlePlaybackError(generation)
            }
        }
    }

    fun togglePauseResume() {
        val current = _state.value
        val track = current.activeTrack ?: return
        when (current.status) {
            DjPlaybackStatus.PLAYING -> {
                synchronized(playerLock) {
                    runCatching { mediaPlayer?.pause() }
                }
                stopProgressTicker()
                _state.update { it.copy(status = DjPlaybackStatus.PAUSED) }
            }
            DjPlaybackStatus.PAUSED -> {
                val generation = synchronized(playerLock) {
                    val mp = mediaPlayer ?: return
                    runCatching {
                        val vol = (current.volume / 100f).coerceIn(0f, 1f)
                        mp.setVolume(vol, vol)
                        mp.start()
                    }
                    playbackGeneration
                }
                _state.update { it.copy(status = DjPlaybackStatus.PLAYING) }
                if (!track.isRadio) {
                    startProgressTicker(generation)
                }
            }
            DjPlaybackStatus.FAILED -> {
                playTrack(track)
            }
            else -> Unit
        }
    }

    fun seekTo(targetMs: Long) {
        val current = _state.value
        if (!current.isSeekable) return
        val maxDur = _progress.value.durationMs.takeIf { it > 0L } ?: current.durationMs
        val clamped = targetMs.coerceIn(0L, maxDur.coerceAtLeast(1L))
        synchronized(playerLock) {
            runCatching {
                mediaPlayer?.seekTo(clamped.toInt())
            }
        }
        _progress.update {
            it.copy(positionMs = clamped, durationMs = maxDur)
        }
    }

    fun setVolume(volumePercent: Int) {
        val clamped = volumePercent.coerceIn(0, 100)
        val scalar = clamped / 100f
        _state.update { it.copy(volume = clamped) }
        synchronized(playerLock) {
            runCatching { mediaPlayer?.setVolume(scalar, scalar) }
        }
    }

    /**
     * Immediately stops and releases the Solo MediaPlayer. Called both by the user's Stop control
     * and automatically by [VoiceCallManager.joinChannel] for clean audio handoff into Agora Voice.
     */
    fun stop() {
        stopProgressTicker()
        synchronized(playerLock) {
            playbackGeneration += 1L
            releasePlayerLocked()
        }
        _progress.value = SoloPlaybackProgress()
        val currentVolume = _state.value.volume
        if (_state.value.activeTrack != null || _state.value.status != DjPlaybackStatus.IDLE) {
            _state.value = SoloPlaybackState(volume = currentVolume)
        }
    }

    private fun handlePlaybackError(generation: Long) {
        stopProgressTicker()
        synchronized(playerLock) {
            if (generation != playbackGeneration) return
            releasePlayerLocked()
        }
        _progress.value = SoloPlaybackProgress()
        _state.update {
            SoloPlaybackState(
                volume = it.volume,
                toastMessage = STREAM_UNAVAILABLE_MSG
            )
        }
    }

    private fun startProgressTicker(generation: Long) {
        stopProgressTicker()
        progressJob = scope.launch {
            while (isActive) {
                delay(500L)
                val snapshot = synchronized(playerLock) {
                    if (generation != playbackGeneration) return@synchronized null
                    val mp = mediaPlayer ?: return@synchronized null
                    runCatching {
                        if (mp.isPlaying) {
                            mp.currentPosition.toLong() to mp.duration.toLong()
                        } else {
                            null
                        }
                    }.getOrNull()
                } ?: continue

                val (pos, dur) = snapshot
                _progress.update { current ->
                    current.copy(
                        positionMs = pos.coerceAtLeast(0L),
                        durationMs = if (dur > 0L) dur else current.durationMs
                    )
                }
            }
        }
    }

    private fun stopProgressTicker() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun releasePlayerLocked() {
        val existing = mediaPlayer
        mediaPlayer = null
        if (existing != null) {
            runCatching { existing.setOnPreparedListener(null) }
            runCatching { existing.setOnCompletionListener(null) }
            runCatching { existing.setOnErrorListener(null) }
            runCatching { if (existing.isPlaying) existing.stop() }
            runCatching { existing.reset() }
            runCatching { existing.release() }
        }
    }

    fun formatMillis(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1000L).toInt()
        val mins = totalSeconds / 60
        val secs = totalSeconds % 60
        return "%d:%02d".format(mins, secs)
    }
}
