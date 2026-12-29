package com.example.audio

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Pure-JVM unit tests verifying durable local-first Music Vault persistence,
 * `RecordingSyncState` transitions, missing-file `CLOUD_ONLY` fallback, deduplicated merging,
 * atomic manifest round-trips, favorites persistence, and cross-API filename sanitization.
 */
class LocalVaultStoreTest {

    private lateinit var tempRoot: File
    private lateinit var vaultDir: File
    private lateinit var stagingDir: File

    @Before
    fun setUp() {
        VaultRecordingRepository.resetForTesting()
        tempRoot = Files.createTempDirectory("morgan_local_vault_test_").toFile()
        vaultDir = File(tempRoot, VaultRecordingRepository.LOCAL_DIR_NAME).apply { mkdirs() }
        stagingDir = File(tempRoot, "recordings").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        VaultRecordingRepository.resetForTesting()
        tempRoot.deleteRecursively()
    }

    private fun writeAudio(name: String, sizeBytes: Int = 2048): File {
        val f = File(stagingDir, name)
        f.writeBytes(ByteArray(sizeBytes) { (it % 127).toByte() })
        return f
    }

    private fun pendingFor(
        file: File,
        title: String = "Chess #C44 Final",
        ext: String = "m4a",
        recordedAtMs: Long = 1_735_000_000_000L
    ) = PendingSavedRecording(
        localFilePath = file.absolutePath,
        suggestedTitle = title,
        gameType = "CHESS",
        roomCode = "C44",
        matchId = "match_chess_1",
        captureMode = RecordingCaptureMode.MIC_ONLY,
        quality = if (ext == "wav") RecordingQualityPreset.LOSSLESS_WAV else RecordingQualityPreset.HQ_AAC_256,
        durationMs = 0L,
        fileSizeBytes = file.length(),
        mimeType = if (ext == "wav") "audio/wav" else "audio/mp4",
        fileExtension = ext,
        recordedAtMs = recordedAtMs,
        participantNames = listOf("Virat", "Riya")
    )

    @Test
    fun offlineSave_persistsLocalOnlyAtomicallyWithMetadataExtraction() = runTest {
        val source = writeAudio("clutch.m4a", sizeBytes = 4096)
        val saved = VaultRecordingRepository.saveLocalRecordingToDir(
            dir = vaultDir,
            pending = pendingFor(source),
            editedTitle = "Clutch Endgame",
            recorderUsername = "@virat",
            linkToMatch = true,
            recorderUid = "u1",
            recordingId = "rec_offline_1",
            metadataResolver = {
                VaultAudioMetadata(
                    durationMs = 84_500L,
                    bitrateKbps = 192,
                    sampleRateHz = 44_100,
                    mimeType = "audio/mp4"
                )
            },
            minFileBytes = VaultRecordingRepository.MIN_RECORDING_BYTES
        ).getOrThrow()

        assertEquals(RecordingSyncState.LOCAL_ONLY, saved.syncStateEnum)
        assertTrue(saved.hasLocalCopy)
        assertFalse(saved.hasRemoteCopy)
        assertEquals(84_500L, saved.durationMs)
        assertEquals(192, saved.bitrateKbps)
        assertEquals(44_100, saved.sampleRateHz)
        assertEquals("audio/mp4", saved.mimeType)
        assertTrue(File(saved.localFilePath).exists())
        assertEquals(4096L, saved.fileSizeBytes)
        // Atomic write must not leave stray temp files behind.
        assertFalse(File(vaultDir, "${VaultRecordingRepository.MANIFEST_FILE_NAME}.tmp").exists())
        assertFalse(File(vaultDir, "rec_offline_1.m4a.tmp").exists())

        val emitted = VaultRecordingRepository.observeRecordings().first()
        assertEquals(1, emitted.size)
        assertEquals("rec_offline_1", emitted.first().id)
    }

    @Test
    fun minRecordingBytesGuard_rejectsCorruptTinyFilesWhenEnforced() {
        val tiny = writeAudio("tiny.m4a", sizeBytes = 512)
        val res = VaultRecordingRepository.saveLocalRecordingToDir(
            dir = vaultDir,
            pending = pendingFor(tiny),
            editedTitle = "Too Small",
            recorderUsername = "me",
            minFileBytes = VaultRecordingRepository.MIN_RECORDING_BYTES
        )
        assertTrue(res.isFailure)
        assertTrue(VaultRecordingRepository.reloadLocalManifestFromDir(vaultDir).isEmpty())
    }

    @Test
    fun uploadFailed_survivesRestartAndRemainsPlayableLocally() {
        val source = writeAudio("failed_upload.m4a", sizeBytes = 2048)
        val saved = VaultRecordingRepository.saveLocalRecordingToDir(
            dir = vaultDir,
            pending = pendingFor(source),
            editedTitle = "Offline Retry Clip",
            recorderUsername = "me",
            recordingId = "rec_retry_1",
            minFileBytes = VaultRecordingRepository.MIN_RECORDING_BYTES
        ).getOrThrow()

        VaultRecordingRepository.markSyncStateInDir(
            dir = vaultDir,
            recordingId = saved.id,
            syncState = RecordingSyncState.UPLOAD_FAILED,
            uploadProgress = 0,
            errorMessage = "Network unreachable"
        )

        VaultRecordingRepository.resetForTesting()
        val reloaded = VaultRecordingRepository.reloadLocalManifestFromDir(vaultDir)
        assertEquals(1, reloaded.size)
        val item = reloaded.first()
        assertEquals(RecordingSyncState.UPLOAD_FAILED, item.syncStateEnum)
        assertEquals("FAILED", item.uploadStatus)
        assertEquals("Network unreachable", item.errorMessage)
        assertTrue(item.hasLocalCopy)
        assertTrue(File(item.localFilePath).exists())
    }

    @Test
    fun missingLocalFileWithRemoteBackup_downgradesGracefullyToCloudOnly() {
        val source = writeAudio("cloud_backed.m4a", sizeBytes = 2048)
        val saved = VaultRecordingRepository.saveLocalRecordingToDir(
            dir = vaultDir,
            pending = pendingFor(source),
            editedTitle = "Backed Up Clip",
            recorderUsername = "me",
            recordingId = "rec_cloud_fallback",
            minFileBytes = VaultRecordingRepository.MIN_RECORDING_BYTES
        ).getOrThrow()

        val remoteUrl = "https://cdn.example.com/game_recordings/rec_cloud_fallback.m4a"
        VaultRecordingRepository.markSyncStateInDir(
            dir = vaultDir,
            recordingId = saved.id,
            syncState = RecordingSyncState.SYNCED,
            uploadProgress = 100,
            remoteUrl = remoteUrl,
            storageKey = "game_recordings/rec_cloud_fallback.m4a",
            mediaStoreUri = "content://media/external/audio/media/99"
        )

        // Simulate user clearing the app-local file externally.
        assertTrue(File(saved.localFilePath).delete())

        VaultRecordingRepository.resetForTesting()
        val reloaded = VaultRecordingRepository.reloadLocalManifestFromDir(vaultDir)
        assertEquals(1, reloaded.size)
        val downgraded = reloaded.first()
        assertEquals(RecordingSyncState.CLOUD_ONLY, downgraded.syncStateEnum)
        assertEquals("", downgraded.localFilePath)
        assertEquals(remoteUrl, downgraded.audioUrl)
        assertEquals(remoteUrl, downgraded.effectiveRemoteUrl)
        assertEquals("content://media/external/audio/media/99", downgraded.mediaStoreUri)
        assertTrue(downgraded.errorMessage.contains("missing", ignoreCase = true))
    }

    @Test
    fun mergeRecordings_deduplicatesByIdAndPromotesToSyncedWhenBothPresent() {
        val localOnly = VaultRecordingItem(
            id = "rec_local",
            title = "Local Clip",
            createdAtMs = 500L,
            storageProvider = VaultRecordingItem.LOCAL_STORAGE_PROVIDER,
            localFilePath = "/files/rec_local.m4a",
            audioUrl = "file:///files/rec_local.m4a",
            syncState = RecordingSyncState.LOCAL_ONLY.wire
        )
        val localBoth = VaultRecordingItem(
            id = "rec_both",
            title = "Final Round Local Title",
            createdAtMs = 400L,
            storageProvider = VaultRecordingItem.LOCAL_STORAGE_PROVIDER,
            localFilePath = "/files/rec_both.m4a",
            audioUrl = "file:///files/rec_both.m4a",
            mediaStoreUri = "content://media/external/audio/media/42",
            syncState = RecordingSyncState.LOCAL_ONLY.wire
        )
        val remoteBoth = VaultRecordingItem(
            id = "rec_both",
            title = "Final Round Cloud Title",
            createdAtMs = 400L,
            storageProvider = "b2",
            storagePath = "game_recordings/rec_both.m4a",
            audioUrl = "https://cdn.example.com/rec_both.m4a",
            syncState = RecordingSyncState.CLOUD_ONLY.wire
        )
        val remoteOnly = VaultRecordingItem(
            id = "rec_remote",
            title = "Squad Highlight",
            createdAtMs = 300L,
            storageProvider = "b2",
            audioUrl = "https://cdn.example.com/rec_remote.m4a"
        )

        val merged = VaultRecordingRepository.mergeRecordings(
            local = listOf(localOnly, localBoth),
            remote = listOf(remoteBoth, remoteOnly)
        )
        assertEquals(listOf("rec_local", "rec_both", "rec_remote"), merged.map { it.id })
        assertEquals(RecordingSyncState.LOCAL_ONLY, merged[0].syncStateEnum)
        assertEquals(RecordingSyncState.SYNCED, merged[1].syncStateEnum)
        assertEquals("Final Round Local Title", merged[1].title)
        assertEquals("content://media/external/audio/media/42", merged[1].mediaStoreUri)
        assertEquals("https://cdn.example.com/rec_both.m4a", merged[1].remoteUrl)
        assertEquals("game_recordings/rec_both.m4a", merged[1].storageKey)
        assertEquals(RecordingSyncState.CLOUD_ONLY, merged[2].syncStateEnum)
    }

    @Test
    fun atomicIndexRoundTrip_preservesAllNewSyncAndMediaStoreFields() {
        val original = VaultRecordingItem(
            id = "rec_sync_roundtrip",
            title = "Ludo \"Sixes\" Highlight",
            gameType = "LUDO",
            roomCode = "L99",
            matchId = "m_ludo_99",
            captureMode = RecordingCaptureMode.CHANNEL_MIX.wire,
            qualityLabel = "AAC 256k",
            mimeType = "audio/mp4",
            fileExtension = "m4a",
            durationMs = 95_000L,
            fileSizeBytes = 2_450_000L,
            bitrateKbps = 256,
            sampleRateHz = 48_000,
            audioUrl = "file:///tmp/rec_sync_roundtrip.m4a",
            storageProvider = VaultRecordingItem.LOCAL_STORAGE_PROVIDER,
            storagePath = "/tmp/rec_sync_roundtrip.m4a",
            recordedByUid = "uid_123",
            recordedByUsername = "alice",
            participantNames = listOf("Alice", "Bob"),
            createdAtMs = 1_735_000_123_456L,
            uploadStatus = "READY",
            syncState = RecordingSyncState.SYNCED.wire,
            localFilePath = "/tmp/rec_sync_roundtrip.m4a",
            mediaStoreUri = "content://media/external/audio/media/77",
            remoteUrl = "https://cdn.example.com/game_recordings/rec_sync_roundtrip.m4a",
            storageKey = "game_recordings/rec_sync_roundtrip.m4a",
            uploadProgress = 100,
            isFavorite = true,
            errorMessage = ""
        )
        val encoded = VaultRecordingRepository.LocalManifestCodec.encode(listOf(original))
        val decoded = VaultRecordingRepository.LocalManifestCodec.decode(encoded)
        assertEquals(1, decoded.size)
        assertEquals(original, decoded.first())
    }

    @Test
    fun toggleFavoriteInDir_persistsAcrossRestart() {
        val source = writeAudio("fav.m4a", sizeBytes = 2048)
        val saved = VaultRecordingRepository.saveLocalRecordingToDir(
            dir = vaultDir,
            pending = pendingFor(source),
            editedTitle = "Favorite Win",
            recorderUsername = "me",
            recordingId = "rec_fav_1",
            minFileBytes = VaultRecordingRepository.MIN_RECORDING_BYTES
        ).getOrThrow()

        assertFalse(saved.isFavorite)
        assertTrue(VaultRecordingRepository.toggleFavoriteInDir(vaultDir, saved.id))

        VaultRecordingRepository.resetForTesting()
        val reloaded = VaultRecordingRepository.reloadLocalManifestFromDir(vaultDir)
        assertTrue(reloaded.first().isFavorite)
        assertTrue(saved.id in VaultRecordingRepository.favoriteIds.value)

        assertFalse(VaultRecordingRepository.toggleFavoriteInDir(vaultDir, saved.id))
        VaultRecordingRepository.resetForTesting()
        assertFalse(VaultRecordingRepository.reloadLocalManifestFromDir(vaultDir).first().isFavorite)
    }

    @Test
    fun sanitizeAudioFileName_stripsIllegalCharsPathTraversalAndForcesExtension() {
        assertEquals("Ludo Final Match.m4a", sanitizeAudioFileName("Ludo: Final/Match*?", "m4a"))
        assertEquals("secret.wav", sanitizeAudioFileName("../../secret.mp3", ".WAV"))
        assertEquals("Morgan_Recording.m4a", sanitizeAudioFileName("///...***   ", "exe"))
        val longName = sanitizeAudioFileName("a".repeat(120), "wav", maxBaseLength = 40)
        assertTrue(longName.endsWith(".wav"))
        assertEquals(44, longName.length)
    }

    @Test
    fun formatPlaybackSpeed_formatsAllFourSteps() {
        assertEquals("1×", formatPlaybackSpeed(1f))
        assertEquals("1.25×", formatPlaybackSpeed(1.25f))
        assertEquals("1.5×", formatPlaybackSpeed(1.5f))
        assertEquals("2×", formatPlaybackSpeed(2f))
    }
}
