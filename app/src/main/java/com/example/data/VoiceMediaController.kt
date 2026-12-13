package com.example.data

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

class VoiceNoteRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtMillis: Long = 0L

    fun startRecording(): Result<Unit> {
        return try {
            cancelAndDelete()
            val file = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
            val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mediaRecorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44100)
                setAudioEncodingBitRate(64000)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = mediaRecorder
            outputFile = file
            startedAtMillis = System.currentTimeMillis()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start voice recording", e)
            cancelAndDelete()
            Result.failure(e)
        }
    }

    fun stopAndCollect(): Result<Pair<File, Int>> {
        val activeRecorder = recorder ?: return Result.failure(IllegalStateException("Not recording"))
        val file = outputFile ?: return Result.failure(IllegalStateException("Missing audio file"))
        val elapsedMs = System.currentTimeMillis() - startedAtMillis
        val durationSec = (elapsedMs / 1000L).toInt().coerceAtLeast(1)
        return try {
            activeRecorder.stop()
            runCatching { activeRecorder.reset() }
            activeRecorder.release()
            recorder = null
            outputFile = null
            if (!file.exists() || !file.canRead() || file.length() <= 0L) {
                runCatching { file.delete() }
                Result.failure(IllegalStateException("Voice recording was empty. Hold or record for at least 1 second."))
            } else {
                Result.success(file to durationSec)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed stopping voice recorder", e)
            runCatching { activeRecorder.reset() }
            runCatching { activeRecorder.release() }
            recorder = null
            runCatching { file.delete() }
            outputFile = null
            val friendly = if (elapsedMs < 600L) {
                IllegalStateException("Recording was too short (${elapsedMs}ms). Record for at least 1 second.", e)
            } else {
                e
            }
            Result.failure(friendly)
        }
    }

    fun getAmplitudeFraction(): Float {
        val raw = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
        return (raw.toFloat() / 22000f).coerceIn(0f, 1f)
    }

    fun cancelAndDelete() {
        recorder?.let { r ->
            runCatching { r.stop() }
            runCatching { r.release() }
        }
        recorder = null
        outputFile?.let { runCatching { it.delete() } }
        outputFile = null
    }

    companion object {
        private const val TAG = "VoiceNoteRecorder"
    }
}

@androidx.compose.runtime.Immutable
data class AudioPlaybackUiState(
    val activeMessageId: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0,
    val speed: Float = 1.0f
)

class VoicePlaybackManager(
    private val scope: CoroutineScope,
    private val context: Context? = null
) {
    private var mediaPlayer: MediaPlayer? = null
    private var isPrepared: Boolean = false
    private var tickerJob: Job? = null
    private var prepareJob: Job? = null
    private var currentUrl: String? = null

    private val _state = MutableStateFlow(AudioPlaybackUiState())
    val state: StateFlow<AudioPlaybackUiState> = _state.asStateFlow()

    fun togglePlay(messageId: String, url: String) {
        if (url.isBlank()) return
        val current = _state.value
        val activePlayer = mediaPlayer
        if (current.activeMessageId == messageId && (activePlayer != null || prepareJob?.isActive == true)) {
            if (!isPrepared || current.isBuffering || activePlayer == null) {
                // Still preparing asynchronously: tapping cancels buffering instead of calling start() illegally.
                release()
                return
            }
            if (current.isPlaying) {
                runCatching { activePlayer.pause() }
                    .onFailure { Log.w(TAG, "Pause failed", it) }
                tickerJob?.cancel()
                _state.value = current.copy(isPlaying = false)
                FeedbackManager.setVoiceNotePlaying(false)
                FeedbackManager.dispatchUi(com.example.data.feedback.FeedbackEventKind.VOICE_NOTE_TOGGLE, id = "vn_pause_$messageId")
            } else {
                val started = runCatching {
                    applyPlaybackSpeed(current.speed)
                    activePlayer.start()
                }.isSuccess
                if (started) {
                    startTicker()
                    _state.value = current.copy(isPlaying = true)
                    FeedbackManager.setVoiceNotePlaying(true)
                    FeedbackManager.dispatchUi(com.example.data.feedback.FeedbackEventKind.VOICE_NOTE_TOGGLE, id = "vn_play_$messageId")
                } else {
                    Log.w(TAG, "Resume failed; resetting player")
                    release()
                }
            }
            return
        }

        release()
        FeedbackManager.dispatchUi(com.example.data.feedback.FeedbackEventKind.VOICE_NOTE_TOGGLE, id = "vn_start_$messageId")
        currentUrl = url
        isPrepared = false
        _state.value = AudioPlaybackUiState(
            activeMessageId = messageId,
            isPlaying = false,
            isBuffering = true,
            speed = current.speed
        )

        val appCtx = context?.applicationContext
        val localCached = if (appCtx != null) MediaFileCache.getLocalFile(appCtx, url, "m4a") else null
        if (localCached != null) {
            startMediaPlayer(localCached.absolutePath)
            return
        }

        if (appCtx != null && (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true))) {
            prepareJob = scope.launch {
                val downloaded = MediaFileCache.getOrDownloadFile(appCtx, url, defaultExt = "m4a")
                if (_state.value.activeMessageId != messageId || currentUrl != url) return@launch
                startMediaPlayer(downloaded?.absolutePath ?: url)
            }
        } else {
            startMediaPlayer(url)
        }
    }

    private fun startMediaPlayer(dataSourcePathOrUrl: String) {
        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(dataSourcePathOrUrl)
                setOnPreparedListener { mp ->
                    if (mp !== mediaPlayer) {
                        runCatching { mp.release() }
                        return@setOnPreparedListener
                    }
                    isPrepared = true
                    val speed = _state.value.speed
                    runCatching {
                        if (speed != 1.0f) {
                            mp.playbackParams = mp.playbackParams.setSpeed(speed)
                        }
                    }
                    val started = runCatching { mp.start() }.isSuccess
                    if (started) {
                        val duration = runCatching { mp.duration }.getOrDefault(1).coerceAtLeast(1)
                        _state.value = _state.value.copy(
                            isPlaying = true,
                            isBuffering = false,
                            durationMs = duration,
                            positionMs = 0
                        )
                        FeedbackManager.setVoiceNotePlaying(true)
                        startTicker()
                    } else {
                        Log.w(TAG, "Failed to start prepared MediaPlayer")
                        release()
                    }
                }
                setOnCompletionListener { mp ->
                    if (mp !== mediaPlayer) return@setOnCompletionListener
                    tickerJob?.cancel()
                    _state.value = _state.value.copy(isPlaying = false, positionMs = 0)
                    FeedbackManager.setVoiceNotePlaying(false)
                    runCatching { mp.seekTo(0) }
                }
                setOnErrorListener { mp, what, extra ->
                    Log.w(TAG, "MediaPlayer error what=$what extra=$extra")
                    if (mp === mediaPlayer) {
                        release()
                    } else {
                        runCatching { mp.release() }
                    }
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
        } catch (e: Exception) {
            Log.e(TAG, "Audio playback failed", e)
            release()
        }
    }

    fun seekToFraction(messageId: String, fraction: Float) {
        val current = _state.value
        if (current.activeMessageId != messageId || !isPrepared) return
        val mp = mediaPlayer ?: return
        val target = (current.durationMs * fraction.coerceIn(0f, 1f)).toInt()
        runCatching { mp.seekTo(target) }
        _state.value = current.copy(positionMs = target)
    }

    fun cycleSpeed(messageId: String) {
        val current = _state.value
        val nextSpeed = when (current.speed) {
            1.0f -> 1.5f
            1.5f -> 2.0f
            else -> 1.0f
        }
        _state.value = current.copy(speed = nextSpeed)
        if (current.activeMessageId == messageId && isPrepared && current.isPlaying) {
            applyPlaybackSpeed(nextSpeed)
        }
    }

    private fun applyPlaybackSpeed(speed: Float) {
        if (!isPrepared) return
        mediaPlayer?.let { mp ->
            runCatching {
                val wasPlaying = mp.isPlaying
                mp.playbackParams = mp.playbackParams.setSpeed(speed)
                if (!wasPlaying) mp.pause()
            }
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                val mp = mediaPlayer
                if (mp != null && isPrepared) {
                    val playing = runCatching { mp.isPlaying }.getOrDefault(false)
                    if (playing) {
                        val pos = runCatching { mp.currentPosition }.getOrDefault(_state.value.positionMs)
                        val dur = runCatching { mp.duration }.getOrDefault(_state.value.durationMs)
                        _state.value = _state.value.copy(
                            positionMs = pos,
                            durationMs = dur.coerceAtLeast(_state.value.durationMs)
                        )
                    }
                }
                delay(200L)
            }
        }
    }

    fun release() {
        prepareJob?.cancel()
        prepareJob = null
        tickerJob?.cancel()
        tickerJob = null
        isPrepared = false
        mediaPlayer?.let { mp ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.reset() }
            runCatching { mp.release() }
        }
        mediaPlayer = null
        currentUrl = null
        FeedbackManager.setVoiceNotePlaying(false)
        _state.value = AudioPlaybackUiState(speed = _state.value.speed)
    }

    companion object {
        private const val TAG = "VoicePlaybackManager"
    }
}
