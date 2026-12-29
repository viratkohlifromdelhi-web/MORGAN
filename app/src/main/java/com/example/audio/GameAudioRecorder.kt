package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.StatFs
import android.util.Log
import com.example.data.FirebaseProvider
import com.example.data.VoiceCallManager
import com.example.history.MatchTelemetryTracker
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Uncapped High-Quality in-game audio recorder supporting two modes:
 * - [RecordingCaptureMode.CHANNEL_MIX]: delegates to Agora `startAudioRecording` via [VoiceCallManager]
 *   (captures local mic + remote voice players mixed together) and publishes RTDB presence under
 *   `rooms/{roomId}/activeRecorders/{uid}` with `onDisconnect().removeValue()`.
 * - [RecordingCaptureMode.MIC_ONLY]: records local microphone directly to disk with ZERO app-level
 *   duration or file-size cap:
 *     - [RecordingQualityPreset.HQ_AAC_256]: AAC-LC `.m4a` at 48 kHz / 256 kbps (~1.9 MB/min)
 *     - [RecordingQualityPreset.LOSSLESS_WAV]: 48 kHz 16-bit PCM `.wav` (~5.8 MB/min)
 */
object GameAudioRecorder {
    private const val TAG = "GameAudioRecorder"
    private const val LOW_DISK_THRESHOLD_BYTES = 150L * 1024L * 1024L // 150 MB warning threshold
    private const val WAV_JOIN_TIMEOUT_MS = 3_000L
    private const val RTDB_ROOMS = "rooms"
    private const val RTDB_ACTIVE_RECORDERS = "activeRecorders"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _sessionState = MutableStateFlow(ActiveRecordingSessionState())
    val sessionState: StateFlow<ActiveRecordingSessionState> = _sessionState.asStateFlow()

    private val _pendingSave = MutableStateFlow<PendingSavedRecording?>(null)
    val pendingSave: StateFlow<PendingSavedRecording?> = _pendingSave.asStateFlow()

    @Volatile
    private var mediaRecorder: MediaRecorder? = null

    @Volatile
    private var audioRecord: AudioRecord? = null

    @Volatile
    private var wavWriterJob: Job? = null

    private val wavPaused = AtomicBoolean(false)
    private val wavStopping = AtomicBoolean(false)

    @Volatile
    private var currentParticipantNames: List<String> = emptyList()

    @Volatile
    private var activePresenceRoomId: String = ""

    fun recordingsDir(context: Context): File =
        File(context.applicationContext.filesDir, "recordings").apply { mkdirs() }

    fun availableDiskBytes(context: Context): Long = runCatching {
        val stat = StatFs(recordingsDir(context).absolutePath)
        stat.availableBlocksLong * stat.blockSizeLong
    }.getOrDefault(Long.MAX_VALUE)

    fun startRecording(
        context: Context,
        mode: RecordingCaptureMode,
        quality: RecordingQualityPreset,
        roomId: String,
        roomCode: String,
        gameType: String,
        matchId: String = MatchTelemetryTracker.currentMatchId(roomId),
        participantNames: List<String> = emptyList(),
        myDisplayName: String = ""
    ): Result<String> {
        val appCtx = context.applicationContext
        if (_sessionState.value.isRecording) {
            return Result.success(_sessionState.value.filePath)
        }

        val freeBytes = availableDiskBytes(appCtx)
        val lowDiskWarn = if (freeBytes < LOW_DISK_THRESHOLD_BYTES) {
            "Low device storage (${formatRecordingBytes(freeBytes)} free)."
        } else null

        val effectiveMode = if (mode == RecordingCaptureMode.CHANNEL_MIX && !VoiceCallManager.state.value.isInVoice) {
            RecordingCaptureMode.MIC_ONLY
        } else {
            mode
        }

        currentParticipantNames = participantNames.filter { it.isNotBlank() }.distinct()
        val nowMs = System.currentTimeMillis()
        val safeGame = gameType.trim().ifBlank { "game" }.lowercase(Locale.US)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date(nowMs))

        if (effectiveMode == RecordingCaptureMode.CHANNEL_MIX) {
            val res = VoiceCallManager.startCallRecording(appCtx)
            return res.map { path ->
                _sessionState.value = ActiveRecordingSessionState(
                    isRecording = true,
                    isPaused = false,
                    mode = RecordingCaptureMode.CHANNEL_MIX,
                    quality = quality,
                    startedAtMs = nowMs,
                    accumulatedElapsedMs = 0L,
                    filePath = path,
                    roomId = roomId,
                    roomCode = roomCode,
                    gameType = gameType,
                    matchId = matchId,
                    freeDiskBytes = freeBytes,
                    lowDiskWarning = lowDiskWarn
                )
                publishActiveRecorderPresence(roomId, myDisplayName, nowMs)
                RecordingForegroundService.startOrUpdate(appCtx, "Recording ${gameType.uppercase(Locale.US)} Voice")
                path
            }.onFailure { err ->
                _sessionState.update { it.copy(errorMessage = err.message ?: "Could not start voice mix recording.") }
            }
        }

        val outFile = File(recordingsDir(appCtx), "morgan_${safeGame}_${stamp}.${quality.extension}")
        val startResult = if (quality == RecordingQualityPreset.LOSSLESS_WAV) {
            startWavMicRecording(outFile, quality.sampleRateHz)
        } else {
            startAacMicRecording(appCtx, outFile, quality)
        }

        return startResult.map {
            _sessionState.value = ActiveRecordingSessionState(
                isRecording = true,
                isPaused = false,
                mode = RecordingCaptureMode.MIC_ONLY,
                quality = quality,
                startedAtMs = nowMs,
                accumulatedElapsedMs = 0L,
                filePath = outFile.absolutePath,
                roomId = roomId,
                roomCode = roomCode,
                gameType = gameType,
                matchId = matchId,
                freeDiskBytes = freeBytes,
                lowDiskWarning = lowDiskWarn
            )
            RecordingForegroundService.startOrUpdate(appCtx, "Recording ${gameType.uppercase(Locale.US)} Mic")
            outFile.absolutePath
        }.onFailure { err ->
            runCatching { if (outFile.exists()) outFile.delete() }
            _sessionState.update { it.copy(errorMessage = err.message ?: "Could not start mic recording.") }
        }
    }

    private fun startAacMicRecording(
        context: Context,
        outFile: File,
        quality: RecordingQualityPreset
    ): Result<Unit> {
        val attempts = listOf(
            quality.sampleRateHz to quality.bitrateKbps * 1000,
            44_100 to 128_000
        ).distinct()
        var lastError: Throwable? = null
        for ((sampleRate, bitRate) in attempts) {
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            try {
                recorder.apply {
                    setAudioSource(MediaRecorder.AudioSource.MIC)
                    setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setAudioSamplingRate(sampleRate)
                    setAudioEncodingBitRate(bitRate)
                    setAudioChannels(1)
                    setMaxDuration(0) // Explicitly ZERO app-level duration cap
                    setMaxFileSize(0L) // Explicitly ZERO app-level size cap
                    setOutputFile(outFile.absolutePath)
                    prepare()
                    start()
                }
                mediaRecorder = recorder
                return Result.success(Unit)
            } catch (err: Throwable) {
                lastError = err
                runCatching { recorder.reset() }
                runCatching { recorder.release() }
                runCatching { if (outFile.exists()) outFile.delete() }
                Log.w(TAG, "AAC recorder start failed at ${sampleRate}Hz/${bitRate / 1000}kbps: ${err.message}")
                if (err is SecurityException) break
            }
        }
        return Result.failure(lastError ?: IllegalStateException("Could not start AAC mic recording."))
    }

    @SuppressLint("MissingPermission")
    private fun startWavMicRecording(
        outFile: File,
        sampleRateHz: Int
    ): Result<Unit> = runCatching {
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(8192)
        val record = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRateHz,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf * 2
        )
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            throw IllegalStateException("Microphone failed to initialize for WAV capture.")
        }
        wavPaused.set(false)
        wavStopping.set(false)
        audioRecord = record
        try {
            record.startRecording()
        } catch (err: Throwable) {
            audioRecord = null
            runCatching { record.release() }
            throw err
        }

        wavWriterJob = scope.launch {
            var totalDataBytes = 0L
            RandomAccessFile(outFile, "rw").use { raf ->
                // Placeholder 44-byte WAV header, finalized in finally block.
                raf.write(ByteArray(44))
                val buf = ByteArray(minBuf)
                try {
                    while (isActive && !wavStopping.get()) {
                        val read = runCatching { record.read(buf, 0, buf.size) }.getOrDefault(-1)
                        if (read < 0) break
                        if (read > 0 && !wavPaused.get()) {
                            raf.write(buf, 0, read)
                            totalDataBytes += read
                        }
                    }
                } finally {
                    runCatching { writeWavHeader(raf, totalDataBytes, sampleRateHz, 1, 16) }
                }
            }
        }
    }

    fun togglePause(context: Context) {
        val current = _sessionState.value
        if (!current.isRecording) return
        val nextPaused = !current.isPaused
        val nowMs = System.currentTimeMillis()
        if (current.mode == RecordingCaptureMode.MIC_ONLY) {
            if (current.quality == RecordingQualityPreset.LOSSLESS_WAV) {
                wavPaused.set(nextPaused)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                runCatching {
                    if (nextPaused) mediaRecorder?.pause() else mediaRecorder?.resume()
                }.onFailure { Log.w(TAG, "MediaRecorder pause/resume warning: ${it.message}") }
            }
        }
        val elapsed = if (nextPaused) {
            current.accumulatedElapsedMs + (nowMs - current.startedAtMs).coerceAtLeast(0L)
        } else {
            current.accumulatedElapsedMs
        }
        _sessionState.update {
            it.copy(
                isPaused = nextPaused,
                startedAtMs = if (nextPaused) 0L else nowMs,
                accumulatedElapsedMs = elapsed
            )
        }
        RecordingForegroundService.startOrUpdate(
            context,
            if (nextPaused) "Game Recording Paused" else "Recording Game Audio"
        )
    }

    fun stopAndStage(context: Context): PendingSavedRecording? {
        val appCtx = context.applicationContext
        val current = _sessionState.value
        if (!current.isRecording) return null
        val wavJobToJoin = if (current.mode != RecordingCaptureMode.CHANNEL_MIX &&
            current.quality == RecordingQualityPreset.LOSSLESS_WAV
        ) {
            wavStopping.set(true)
            val rec = audioRecord
            runCatching { rec?.stop() }
            wavWriterJob
        } else null

        if (wavJobToJoin != null) {
            kotlinx.coroutines.runBlocking {
                kotlinx.coroutines.withTimeoutOrNull(WAV_JOIN_TIMEOUT_MS) {
                    wavJobToJoin.join()
                }
            }
            if (wavJobToJoin.isActive) {
                Log.w(TAG, "WAV writer job did not complete within ${WAV_JOIN_TIMEOUT_MS}ms; cancelling.")
                wavJobToJoin.cancel()
            }
        }
        return finalizeStopAndStage(appCtx, current)
    }

    /**
     * Non-blocking variant of [stopAndStage] for coroutine callers so WAV header finalization
     * suspends cleanly off the calling thread before releasing [AudioRecord] and reading file size.
     */
    suspend fun stopAndStageAsync(context: Context): PendingSavedRecording? {
        val appCtx = context.applicationContext
        val current = _sessionState.value
        if (!current.isRecording) return null
        if (current.mode != RecordingCaptureMode.CHANNEL_MIX &&
            current.quality == RecordingQualityPreset.LOSSLESS_WAV
        ) {
            wavStopping.set(true)
            val rec = audioRecord
            runCatching { rec?.stop() }
            val job = wavWriterJob
            if (job != null) {
                kotlinx.coroutines.withTimeoutOrNull(WAV_JOIN_TIMEOUT_MS) {
                    job.join()
                }
                if (job.isActive) {
                    Log.w(TAG, "WAV writer job did not complete within ${WAV_JOIN_TIMEOUT_MS}ms; cancelling.")
                    job.cancel()
                }
            }
        }
        return finalizeStopAndStage(appCtx, current)
    }

    private fun finalizeStopAndStage(
        appCtx: Context,
        current: ActiveRecordingSessionState
    ): PendingSavedRecording? {
        val nowMs = System.currentTimeMillis()
        val elapsedMs = current.accumulatedElapsedMs +
            if (!current.isPaused && current.startedAtMs > 0L) (nowMs - current.startedAtMs).coerceAtLeast(0L) else 0L

        var finalPath = current.filePath
        var finalExt = current.quality.extension
        var finalMime = current.quality.mimeType
        var stopFailed = false

        if (current.mode == RecordingCaptureMode.CHANNEL_MIX) {
            // Defer MediaStore export until SaveRecordingSheet so the user can edit the title,
            // toggle "Also save copy to device Music/Recordings", and export with sanitized
            // metadata (TITLE/ARTIST/ALBUM/DURATION + IS_PENDING) via MediaStoreAudioExporter.
            val saved = VoiceCallManager.stopCallRecording(exportToMediaStore = false)
            if (saved != null) {
                finalPath = saved.filePath
                finalExt = saved.fileName.substringAfterLast('.', "aac").lowercase(Locale.US)
                finalMime = if (finalExt == "wav") "audio/wav" else "audio/aac"
            }
            clearActiveRecorderPresence()
        } else if (current.quality == RecordingQualityPreset.LOSSLESS_WAV) {
            wavStopping.set(true)
            val rec = audioRecord
            val job = wavWriterJob
            audioRecord = null
            wavWriterJob = null
            runCatching { rec?.stop() }
            // Wait briefly for wavWriterJob to flush trailing PCM bytes & finalize the 44-byte RIFF header.
            if (job != null && job.isActive) {
                runCatching {
                    kotlinx.coroutines.runBlocking {
                        kotlinx.coroutines.withTimeoutOrNull(WAV_JOIN_TIMEOUT_MS) { job.join() }
                    }
                }
                if (job.isActive) runCatching { job.cancel() }
            }
            runCatching { rec?.release() }
        } else {
            val rec = mediaRecorder
            mediaRecorder = null
            runCatching { rec?.stop() }
                .onFailure {
                    stopFailed = true
                    Log.w(TAG, "MediaRecorder stop warning: ${it.message}")
                }
            runCatching { rec?.release() }
        }

        RecordingForegroundService.stop(appCtx)

        val file = File(finalPath)
        val sizeBytes = if (file.exists()) file.length() else 0L
        if (current.mode == RecordingCaptureMode.MIC_ONLY && (sizeBytes <= 0L || (stopFailed && sizeBytes <= 44L))) {
            runCatching { if (file.exists()) file.delete() }
            _sessionState.value = ActiveRecordingSessionState(
                errorMessage = "Recording was too short or empty to save."
            )
            return null
        }

        val probed = if (file.exists() && file.length() > 0L) {
            VaultRecordingRepository.extractAudioMetadata(file)
        } else {
            VaultAudioMetadata()
        }
        val resolvedDurationMs = probed.durationMs.takeIf { it > 0L } ?: elapsedMs
        val resolvedMime = probed.mimeType.takeIf { it.startsWith("audio/") } ?: finalMime

        _sessionState.value = ActiveRecordingSessionState()

        val cleanGameLabel = current.gameType.replace('_', ' ').lowercase(Locale.US)
            .replaceFirstChar { it.uppercaseChar() }
        val codeSuffix = if (current.roomCode.isNotBlank()) " #${current.roomCode}" else ""
        val staged = PendingSavedRecording(
            localFilePath = finalPath,
            suggestedTitle = "$cleanGameLabel$codeSuffix Recording",
            gameType = current.gameType,
            roomCode = current.roomCode,
            matchId = current.matchId,
            captureMode = current.mode,
            quality = current.quality,
            durationMs = resolvedDurationMs,
            fileSizeBytes = sizeBytes,
            mimeType = resolvedMime,
            fileExtension = finalExt,
            recordedAtMs = nowMs,
            participantNames = currentParticipantNames,
            bitrateKbps = probed.bitrateKbps.takeIf { it > 0 } ?: current.quality.bitrateKbps,
            sampleRateHz = probed.sampleRateHz.takeIf { it > 0 } ?: current.quality.sampleRateHz
        )
        _pendingSave.value = staged
        return staged
    }

    /**
     * Stops an active recording and saves it directly into the local Music Vault manifest.
     * Used during task removal (`onTaskRemoved`) so recordings survive process termination.
     */
    fun stopAndSaveLocallyBlocking(context: Context): VaultRecordingItem? {
        val staged = stopAndStage(context) ?: return null
        val saved = VaultRecordingRepository.saveLocalRecordingBlocking(
            context = context,
            pending = staged,
            editedTitle = staged.suggestedTitle,
            recorderUsername = FirebaseProvider.getAuth().getOrNull()?.currentUser?.displayName
                ?.ifBlank { "me" } ?: "me",
            recorderPhotoUrl = FirebaseProvider.getAuth().getOrNull()?.currentUser?.photoUrl?.toString().orEmpty(),
            linkToMatch = staged.matchId.isNotBlank()
        ).getOrNull()
        if (saved != null) {
            _pendingSave.value = null
        }
        return saved
    }

    fun dismissPendingSave(deleteFile: Boolean = false) {
        val current = _pendingSave.value
        _pendingSave.value = null
        if (deleteFile && current != null) {
            runCatching {
                val f = File(current.localFilePath)
                if (f.exists()) f.delete()
            }
        }
    }

    fun clearError() {
        _sessionState.update { it.copy(errorMessage = null, lowDiskWarning = null) }
    }

    fun currentElapsedMs(nowMs: Long = System.currentTimeMillis()): Long {
        val s = _sessionState.value
        if (!s.isRecording) return 0L
        return s.accumulatedElapsedMs +
            if (!s.isPaused && s.startedAtMs > 0L) (nowMs - s.startedAtMs).coerceAtLeast(0L) else 0L
    }

    /**
     * Publishes recording presence under `rooms/{roomId}/activeRecorders/{uid}`
     * with automatic `onDisconnect().removeValue()` cleanup.
     */
    private fun publishActiveRecorderPresence(roomId: String, displayName: String, startedAtMs: Long) {
        val cleanRoom = roomId.trim()
        val authUser = FirebaseProvider.getAuth().getOrNull()?.currentUser ?: return
        if (cleanRoom.isBlank()) return
        activePresenceRoomId = cleanRoom
        runCatching {
            val ref = FirebaseProvider.rtdb().reference
                .child(RTDB_ROOMS)
                .child(cleanRoom)
                .child(RTDB_ACTIVE_RECORDERS)
                .child(authUser.uid)
            ref.onDisconnect().removeValue()
            ref.setValue(
                mapOf(
                    "uid" to authUser.uid,
                    "name" to displayName.ifBlank { authUser.displayName.orEmpty().ifBlank { "Player" } },
                    "startedAtMs" to startedAtMs
                )
            )
        }
    }

    private fun clearActiveRecorderPresence() {
        val cleanRoom = activePresenceRoomId.trim()
        activePresenceRoomId = ""
        val authUser = FirebaseProvider.getAuth().getOrNull()?.currentUser ?: return
        if (cleanRoom.isBlank()) return
        runCatching {
            FirebaseProvider.rtdb().reference
                .child(RTDB_ROOMS)
                .child(cleanRoom)
                .child(RTDB_ACTIVE_RECORDERS)
                .child(authUser.uid)
                .removeValue()
        }
    }

    fun observeActiveRecorders(roomId: String): Flow<List<ActiveRoomRecorderInfo>> = callbackFlow {
        val cleanRoom = roomId.trim()
        if (cleanRoom.isBlank()) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }
        val db = FirebaseProvider.getRealtimeDatabase().getOrNull()
        if (db == null) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }
        val ref = db.reference.child(RTDB_ROOMS).child(cleanRoom).child(RTDB_ACTIVE_RECORDERS)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = snapshot.children.mapNotNull { child ->
                    val uid = child.child("uid").value?.toString().orEmpty().ifBlank { child.key.orEmpty() }
                    val name = child.child("name").value?.toString().orEmpty().ifBlank { "Player" }
                    val started = (child.child("startedAtMs").value as? Number)?.toLong() ?: 0L
                    if (uid.isBlank()) null else ActiveRoomRecorderInfo(uid, name, started)
                }
                trySend(list)
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(emptyList())
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    private fun writeWavHeader(
        raf: RandomAccessFile,
        dataLength: Long,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ) {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val riffSize = dataLength + 36L
        raf.seek(0)
        raf.writeBytes("RIFF")
        raf.writeIntLE(riffSize.toInt())
        raf.writeBytes("WAVE")
        raf.writeBytes("fmt ")
        raf.writeIntLE(16)
        raf.writeShortLE(1.toShort()) // PCM
        raf.writeShortLE(channels.toShort())
        raf.writeIntLE(sampleRate)
        raf.writeIntLE(byteRate)
        raf.writeShortLE(blockAlign)
        raf.writeShortLE(bitsPerSample.toShort())
        raf.writeBytes("data")
        raf.writeIntLE(dataLength.toInt())
    }

    private fun RandomAccessFile.writeIntLE(v: Int) {
        write(v and 0xFF)
        write((v shr 8) and 0xFF)
        write((v shr 16) and 0xFF)
        write((v shr 24) and 0xFF)
    }

    private fun RandomAccessFile.writeShortLE(v: Short) {
        val i = v.toInt()
        write(i and 0xFF)
        write((i shr 8) and 0xFF)
    }
}
