package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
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
 * High-reliability Solo Music Player backed by AndroidX Media3 [ExoPlayer].
 *
 * - Supports HTTP/HTTPS cross-protocol redirects (Audius 302 content-node redirects and Radio Browser
 *   Icecast/Shoutcast streams), custom `User-Agent`, chunked streams, and local cached Vault MP3 files.
 * - Uses `C.USAGE_MEDIA` + `C.AUDIO_CONTENT_TYPE_MUSIC` with `handleAudioFocus = false` so game
 *   `SoundPool` SFX (dice rolls, captures, moves) never duck or stutter.
 * - Automatically yields via [stop] whenever [VoiceCallManager.joinChannel] connects to Agora Voice.
 */
object SoloMusicPlayer {
    private const val TAG = "SoloMusicPlayer"
    private const val USER_AGENT = "MorganAndroid/1.0"
    private const val STREAM_UNAVAILABLE_MSG = "Stream unavailable — try another station or track"
    private const val VOICE_DUCK_FACTOR = 0.28f
    private const val DUCK_DOWN_DURATION_MS = 160L
    private const val DUCK_UP_DURATION_MS = 360L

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

    /**
     * Plays a Community Music Vault `.mp3` track in Solo Listening mode.
     * Uses locally cached `MediaFileCache` disk file when available, otherwise streams directly
     * while prefetching to disk in the background and incrementing Firestore `playCount`.
     */
    fun playVaultTrack(context: Context, track: SharedTrack) {
        val appCtx = context.applicationContext
        init(appCtx)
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

        ioScope.launch {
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
        val rawSource = sourcePathOverride?.takeIf { it.isNotBlank() } ?: track.streamUrl.trim()
        if (rawSource.isBlank()) {
            _state.update { it.copy(toastMessage = STREAM_UNAVAILABLE_MSG) }
            return
        }

        val ctx = appContext
        if (ctx == null) {
            Log.e(TAG, "SoloMusicPlayer.init(context) has not been called yet")
            _state.update { it.copy(toastMessage = STREAM_UNAVAILABLE_MSG) }
            return
        }

        val currentVol = _state.value.volume.coerceIn(0, 100)
        val generation = playbackGeneration.incrementAndGet()
        activeGeneration = generation
        activeTrackRef = track
        activeRetryAttempted = false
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
                    generation = generation
                )
            }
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
                    _state.update { it.copy(status = nextStatus, toastMessage = null) }
                    runCatching {
                        player.volume = effectiveVolumeScalar(current.volume)
                        player.play()
                    }
                    if (!track.isRadio) {
                        startProgressTicker(generation)
                    }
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

    /**
     * Smoothly ducks Solo Music playback volume while someone speaks inside an active Agora voice
     * channel (Smart Auto-Ducking) and gently restores full volume once speech pauses.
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
        return (volumePercent.coerceIn(0, 100) / 100f) * duckMultiplier.coerceIn(0f, 1f)
    }

    /**
     * Immediately stops Solo playback. Called both by the user's Stop control
     * and when a Room DJ broadcast explicitly starts playing.
     */
    fun stop() {
        playbackGeneration.incrementAndGet()
        activeTrackRef = null
        activeSourceUsed = ""
        voiceDuckActive = false
        duckMultiplier = 1.0f
        duckJob?.cancel()
        duckJob = null
        stopProgressTicker()
        _progress.value = SoloPlaybackProgress()
        val currentVolume = _state.value.volume
        if (_state.value.activeTrack != null || _state.value.status != DjPlaybackStatus.IDLE) {
            _state.value = SoloPlaybackState(volume = currentVolume)
        }
        mainScope.launch {
            runCatching {
                exoPlayer?.stop()
                exoPlayer?.clearMediaItems()
            }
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
            return if (file.exists()) Uri.fromFile(file) else Uri.parse(trimmed)
        }
        val finalUrl = RoomDjRepository.resolvePlayableStreamUrl(trimmed, sourceType)
        return Uri.parse(finalUrl)
    }

    @OptIn(UnstableApi::class)
    private fun getOrCreatePlayerOnMain(context: Context): ExoPlayer {
        exoPlayer?.let { return it }

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(18_000)
            .setDefaultRequestProperties(
                mapOf(
                    "Accept" to "*/*",
                    "Icy-MetaData" to "0"
                )
            )

        val dataSourceFactory = DefaultDataSource.Factory(context.applicationContext, httpFactory)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        return ExoPlayer.Builder(context.applicationContext)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttrs, /* handleAudioFocus = */ false)
            .build()
            .also { player ->
                player.addListener(playerListener)
                exoPlayer = player
            }
    }

    private fun startExoPlaybackOnMain(
        context: Context,
        mediaUri: Uri,
        track: DjTrack,
        volumePercent: Int,
        generation: Long
    ) {
        try {
            val player = getOrCreatePlayerOnMain(context)
            player.stop()
            player.clearMediaItems()
            player.volume = effectiveVolumeScalar(volumePercent)
            player.setMediaItem(MediaItem.fromUri(mediaUri))
            player.prepare()
            player.playWhenReady = true
        } catch (err: Throwable) {
            Log.e(TAG, "ExoPlayer setup failed for ${track.title} ($mediaUri)", err)
            handlePlaybackError(generation)
        }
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
                            else it.copy(status = DjPlaybackStatus.BUFFERING)
                        }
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
                            toastMessage = null
                        )
                    }
                    if (!track.isRadio && player.playWhenReady) {
                        startProgressTicker(generation)
                    } else {
                        stopProgressTicker()
                    }
                }
                Player.STATE_ENDED -> {
                    stopProgressTicker()
                    activeTrackRef = null
                    _progress.value = SoloPlaybackProgress()
                    _state.update { SoloPlaybackState(volume = it.volume) }
                }
                Player.STATE_IDLE -> Unit
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val generation = activeGeneration
            if (playbackGeneration.get() != generation) return
            val track = activeTrackRef
            val ctx = appContext
            Log.w(
                TAG,
                "Solo ExoPlayer error (${error.errorCodeName}) for ${track?.title}: ${error.message}",
                error
            )

            // Automatic recovery #1: For finite MP3 tracks (Vault & Audius), evict any corrupt local cache
            // and download a fresh copy to play directly from disk.
            val cacheName = track?.let { RoomDjRepository.cacheFileNameForTrack(it) }.orEmpty()
            if (!activeRetryAttempted && track != null && ctx != null && cacheName.isNotBlank() && track.streamUrl.isNotBlank()) {
                activeRetryAttempted = true
                val failedSource = activeSourceUsed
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
                                generation = generation
                            )
                        }
                    } else {
                        handlePlaybackError(generation)
                    }
                }
                return
            }

            // Automatic recovery #2: If pre-resolved URL differed from original streamUrl, retry original once.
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
                    generation = generation
                )
                return
            }

            handlePlaybackError(generation)
        }
    }

    private fun handlePlaybackError(generation: Long) {
        if (playbackGeneration.get() != generation) return
        stopProgressTicker()
        activeTrackRef = null
        activeSourceUsed = ""
        _progress.value = SoloPlaybackProgress()
        _state.update {
            SoloPlaybackState(
                volume = it.volume,
                toastMessage = STREAM_UNAVAILABLE_MSG
            )
        }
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
                delay(500L)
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
