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

data class AudioPlaybackUiState(
    val activeMessageId: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0,
    val speed: Float = 1.0f
)

class VoicePlaybackManager(private val scope: CoroutineScope) {
    private var mediaPlayer: MediaPlayer? = null
    private var tickerJob: Job? = null
    private var currentUrl: String? = null

    private val _state = MutableStateFlow(AudioPlaybackUiState())
    val state: StateFlow<AudioPlaybackUiState> = _state.asStateFlow()

    fun togglePlay(messageId: String, url: String) {
        val current = _state.value
        if (current.activeMessageId == messageId && mediaPlayer != null) {
            if (current.isPlaying) {
                mediaPlayer?.pause()
                tickerJob?.cancel()
                _state.value = current.copy(isPlaying = false)
            } else {
                applyPlaybackSpeed(current.speed)
                mediaPlayer?.start()
                startTicker()
                _state.value = current.copy(isPlaying = true)
            }
            return
        }

        release()
        currentUrl = url
        _state.value = AudioPlaybackUiState(
            activeMessageId = messageId,
            isPlaying = false,
            isBuffering = true,
            speed = current.speed
        )

        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(url)
                setOnPreparedListener { mp ->
                    val speed = _state.value.speed
                    runCatching { mp.playbackParams = mp.playbackParams.setSpeed(speed) }
                    mp.start()
                    _state.value = _state.value.copy(
                        isPlaying = true,
                        isBuffering = false,
                        durationMs = mp.duration.coerceAtLeast(1),
                        positionMs = 0
                    )
                    startTicker()
                }
                setOnCompletionListener {
                    tickerJob?.cancel()
                    _state.value = _state.value.copy(isPlaying = false, positionMs = 0)
                    runCatching { seekTo(0) }
                }
                setOnErrorListener { _, _, _ ->
                    release()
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
        if (current.activeMessageId != messageId) return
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
        if (current.activeMessageId == messageId) {
            applyPlaybackSpeed(nextSpeed)
        }
    }

    private fun applyPlaybackSpeed(speed: Float) {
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
                if (mp != null && mp.isPlaying) {
                    _state.value = _state.value.copy(
                        positionMs = mp.currentPosition,
                        durationMs = mp.duration.coerceAtLeast(_state.value.durationMs)
                    )
                }
                delay(200L)
            }
        }
    }

    fun release() {
        tickerJob?.cancel()
        tickerJob = null
        mediaPlayer?.let { mp ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        mediaPlayer = null
        currentUrl = null
        _state.value = AudioPlaybackUiState(speed = _state.value.speed)
    }

    companion object {
        private const val TAG = "VoicePlaybackManager"
    }
}
