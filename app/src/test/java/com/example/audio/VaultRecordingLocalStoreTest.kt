package com.example.audio

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class VaultRecordingLocalStoreTest {

    private lateinit var tempRoot: File
    private lateinit var vaultDir: File
    private lateinit var captureDir: File

    @Before
    fun setUp() {
        VaultRecordingRepository.resetForTesting()
        tempRoot = Files.createTempDirectory("morgan_vault_test_").toFile()
        vaultDir = File(tempRoot, "music_vault_recordings").apply { mkdirs() }
        captureDir = File(tempRoot, "recordings").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        VaultRecordingRepository.resetForTesting()
        tempRoot.deleteRecursively()
    }

    private fun writeDummyAudio(name: String, bytes: ByteArray = "FAKE_AUDIO_BYTES_1234567890".toByteArray()): File {
        val f = File(captureDir, name)
        f.writeBytes(bytes)
        return f
    }

    private fun pendingFor(file: File, title: String = "Ludo #AB12 Recording", matchId: String = "match_42") =
        PendingSavedRecording(
            localFilePath = file.absolutePath,
            suggestedTitle = title,
            gameType = "LUDO",
            roomCode = "AB12",
            matchId = matchId,
            captureMode = RecordingCaptureMode.MIC_ONLY,
            quality = RecordingQualityPreset.HQ_AAC_256,
            durationMs = 65_000L,
            fileSizeBytes = file.length(),
            mimeType = "audio/mp4",
            fileExtension = "m4a",
            recordedAtMs = 1_700_000_000_000L,
            participantNames = listOf("Aria", "Dev")
        )

    @Test
    fun saveLocalRecordingToDir_persistsFileAndManifestLocallyWithoutUpload() = runTest {
        val source = writeDummyAudio("staged.m4a")
        val expectedSize = source.length()
        val pending = pendingFor(source)

        val result = VaultRecordingRepository.saveLocalRecordingToDir(
            dir = vaultDir,
            pending = pending,
            editedTitle = "Epic Win \"Final Roll\"",
            recorderUsername = "@alice",
            linkToMatch = true,
            recorderUid = ""
        )

        assertTrue(result.isSuccess)
        val saved = result.getOrThrow()
        assertTrue(saved.isLocal)
        assertEquals(VaultRecordingItem.LOCAL_STORAGE_PROVIDER, saved.storageProvider)
        assertEquals("READY", saved.uploadStatus)
        assertEquals("Epic Win \"Final Roll\"", saved.title)
        assertEquals("alice", saved.recordedByUsername)
        assertEquals("match_42", saved.matchId)
        assertEquals(listOf("Aria", "Dev"), saved.participantNames)
        assertTrue(saved.audioUrl.startsWith("file:///"))
        assertFalse(saved.audioUrl.startsWith("http"))
        assertTrue(File(saved.storagePath).exists())
        assertEquals(expectedSize, saved.fileSizeBytes)
        assertEquals(expectedSize, File(saved.storagePath).length())
        // Staging file inside recordings/ is cleaned up only after manifest commit.
        assertFalse(source.exists())
        assertTrue(File(vaultDir, VaultRecordingRepository.MANIFEST_FILE_NAME).exists())

        // Reactive flow emits immediately without Firebase/auth initialization.
        val emitted = VaultRecordingRepository.observeRecordings().first()
        assertEquals(1, emitted.size)
        assertEquals(saved.id, emitted.first().id)
        assertEquals(saved.id, VaultRecordingRepository.getLastCached().first().id)
    }

    @Test
    fun reloadLocalManifestFromDir_survivesSimulatedAppRestart() {
        val source = writeDummyAudio("restart_test.m4a")
        val saved = VaultRecordingRepository.saveLocalRecordingToDir(
            dir = vaultDir,
            pending = pendingFor(source, title = "Late Night Chess"),
            editedTitle = "Late Night Chess",
            recorderUsername = "bob",
            linkToMatch = false
        ).getOrThrow()

        // Simulate cold process restart by clearing all in-memory state.
        VaultRecordingRepository.resetForTesting()
        assertTrue(VaultRecordingRepository.getLastCached().isEmpty())

        val reloaded = VaultRecordingRepository.reloadLocalManifestFromDir(vaultDir)
        assertEquals(1, reloaded.size)
        assertEquals(saved.id, reloaded.first().id)
        assertEquals("Late Night Chess", reloaded.first().title)
        assertEquals("", reloaded.first().matchId)
        assertTrue(reloaded.first().isLocal)
        assertEquals(File(saved.storagePath).length(), reloaded.first().fileSizeBytes)
    }

    @Test
    fun renameAndDeleteLocalRecording_workOfflineAndUpdateManifest() = runTest {
        val source = writeDummyAudio("manage.m4a")
        val saved = VaultRecordingRepository.saveLocalRecordingToDir(
            dir = vaultDir,
            pending = pendingFor(source),
            editedTitle = "Initial Title",
            recorderUsername = "me"
        ).getOrThrow()

        // Local recordings are manageable even when signed out (blank uid).
        assertTrue(VaultRecordingRepository.canManage(saved, currentUid = ""))

        val renameRes = VaultRecordingRepository.renameLocalRecordingInDir(vaultDir, saved.id, "Renamed Clutch")
        assertTrue(renameRes.isSuccess)
        assertEquals("Renamed Clutch", VaultRecordingRepository.getLastCached().first().title)

        VaultRecordingRepository.resetForTesting()
        assertEquals("Renamed Clutch", VaultRecordingRepository.reloadLocalManifestFromDir(vaultDir).first().title)

        val deleteRes = VaultRecordingRepository.deleteLocalRecordingInDir(vaultDir, saved)
        assertTrue(deleteRes.isSuccess)
        assertFalse(File(saved.storagePath).exists())
        assertTrue(VaultRecordingRepository.getLastCached().isEmpty())

        VaultRecordingRepository.resetForTesting()
        assertTrue(VaultRecordingRepository.reloadLocalManifestFromDir(vaultDir).isEmpty())
    }

    @Test
    fun saveLocalRecordingToDir_rejectsMissingAndZeroByteFiles() {
        val missing = File(captureDir, "does_not_exist.m4a")
        val missingRes = VaultRecordingRepository.saveLocalRecordingToDir(
            dir = vaultDir,
            pending = pendingFor(missing),
            editedTitle = "Missing",
            recorderUsername = "me"
        )
        assertTrue(missingRes.isFailure)

        val empty = File(captureDir, "empty.m4a").apply { writeBytes(ByteArray(0)) }
        val emptyRes = VaultRecordingRepository.saveLocalRecordingToDir(
            dir = vaultDir,
            pending = pendingFor(empty),
            editedTitle = "Empty",
            recorderUsername = "me"
        )
        assertTrue(emptyRes.isFailure)
        assertTrue(VaultRecordingRepository.reloadLocalManifestFromDir(vaultDir).isEmpty())
    }

    @Test
    fun saveLocalRecordingToDir_probesDurationWhenMissingAndPreservesNonStagingSource() {
        val externalDir = File(tempRoot, "external").apply { mkdirs() }
        val source = File(externalDir, "clip.wav").apply { writeBytes(ByteArray(128) { 7 }) }
        val pending = pendingFor(source).copy(
            durationMs = 0L,
            fileExtension = "wav",
            mimeType = "audio/wav",
            quality = RecordingQualityPreset.LOSSLESS_WAV
        )

        val saved = VaultRecordingRepository.saveLocalRecordingToDir(
            dir = vaultDir,
            pending = pending,
            editedTitle = "Probed Clip",
            recorderUsername = "me",
            durationResolver = { 12_345L }
        ).getOrThrow()

        assertEquals(12_345L, saved.durationMs)
        assertEquals("wav", saved.fileExtension)
        assertTrue(source.exists()) // Non-staging file is preserved.
        assertTrue(File(saved.storagePath).exists())
    }

    @Test
    fun reloadLocalManifestFromDir_prunesMissingAudioFilesAndHandlesCorruptJson() {
        val source = writeDummyAudio("gone.m4a")
        val saved = VaultRecordingRepository.saveLocalRecordingToDir(
            dir = vaultDir,
            pending = pendingFor(source),
            editedTitle = "Will Disappear",
            recorderUsername = "me"
        ).getOrThrow()
        assertTrue(File(saved.storagePath).delete())

        val afterPrune = VaultRecordingRepository.reloadLocalManifestFromDir(vaultDir)
        assertTrue(afterPrune.isEmpty())

        // Corrupt JSON must not crash.
        File(vaultDir, VaultRecordingRepository.MANIFEST_FILE_NAME).writeText("{not valid json")
        val afterCorrupt = VaultRecordingRepository.reloadLocalManifestFromDir(vaultDir)
        assertNotNull(afterCorrupt)
        assertTrue(afterCorrupt.isEmpty())
    }

    @Test
    fun manifestCodec_roundTripsSpecialCharactersAndUnicode() {
        val item = VaultRecordingItem(
            id = "rec_special_1",
            title = "Match \"1\" \\ Win\nGG 🎉",
            gameType = "CHESS",
            roomCode = "Z99",
            matchId = "m_9",
            captureMode = RecordingCaptureMode.CHANNEL_MIX.wire,
            qualityLabel = "WAV 48k",
            mimeType = "audio/wav",
            fileExtension = "wav",
            durationMs = 123_456L,
            fileSizeBytes = 987_654L,
            bitrateKbps = 768,
            sampleRateHz = 48_000,
            audioUrl = "file:///tmp/rec_special_1.wav",
            storageProvider = VaultRecordingItem.LOCAL_STORAGE_PROVIDER,
            storagePath = "/tmp/rec_special_1.wav",
            recordedByUid = "local",
            recordedByUsername = "virat",
            participantNames = listOf("A\"B", "C\\D"),
            createdAtMs = 1_700_000_000_123L,
            uploadStatus = "READY"
        )
        val encoded = VaultRecordingRepository.LocalManifestCodec.encode(listOf(item))
        val decoded = VaultRecordingRepository.LocalManifestCodec.decode(encoded)
        assertEquals(1, decoded.size)
        assertEquals(item, decoded.first())
    }

    @Test
    fun mergeRecordings_prefersLocalAndSortsNewestFirst() {
        val remoteOld = VaultRecordingItem(id = "r1", title = "Remote Old", createdAtMs = 100L, storageProvider = "b2", audioUrl = "https://example.com/r1.m4a")
        val remoteSame = VaultRecordingItem(id = "r2", title = "Remote Title", createdAtMs = 200L, storageProvider = "b2", audioUrl = "https://example.com/r2.m4a")
        val localOverride = VaultRecordingItem(id = "r2", title = "Local Title", createdAtMs = 200L, storageProvider = "local", audioUrl = "file:///r2.m4a")
        val localNew = VaultRecordingItem(id = "r3", title = "Local New", createdAtMs = 300L, storageProvider = "local", audioUrl = "file:///r3.m4a")

        val merged = VaultRecordingRepository.mergeRecordings(
            local = listOf(localOverride, localNew),
            remote = listOf(remoteOld, remoteSame)
        )
        assertEquals(listOf("r3", "r2", "r1"), merged.map { it.id })
        assertEquals("Local Title", merged[1].title)
        assertTrue(merged[1].isLocal)
    }

    @Test
    fun serverUploadPolicy_isDisabledByDefault() {
        assertFalse(RecordingUploadWorker.SERVER_UPLOAD_ENABLED)
    }

    @Test
    fun formattingHelpers_useAsciiDigits() {
        assertEquals("01:05", formatRecordingDuration(65_000L))
        assertEquals("1:02:03", formatRecordingDuration(3_723_000L))
        assertEquals("0 KB", formatRecordingBytes(0L))
        assertEquals("1.5 MB", formatRecordingBytes(1_572_864L))
    }
}
