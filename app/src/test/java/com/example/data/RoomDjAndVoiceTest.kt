package com.example.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomDjAndVoiceTest {

    @Test
    fun localDjControlState_defaultVolumeMatchesVoiceManagerDefault() {
        val state = LocalDjControlState()
        assertEquals(40, state.musicVolume)
        assertEquals(VoiceCallManager.djState.value.musicVolume, state.musicVolume)
        assertEquals(40, RoomDjState().volume)
        assertEquals(DjPlaybackStatus.IDLE, state.status)
        assertFalse(state.isBroadcasting)
    }

    @Test
    fun isPlaylistStreamUrl_detectsManifestFormatsAndAllowsDirectStreams() {
        assertTrue(RoomDjRepository.isPlaylistStreamUrl("https://stream.example.com/live/playlist.m3u8?token=abc"))
        assertTrue(RoomDjRepository.isPlaylistStreamUrl("https://stream.example.com/listen.PLS#main"))
        assertTrue(RoomDjRepository.isPlaylistStreamUrl("http://radio.example.com/station.m3u"))
        assertTrue(RoomDjRepository.isPlaylistStreamUrl("https://radio.example.com/feed.asx"))
        assertTrue(RoomDjRepository.isPlaylistStreamUrl("https://radio.example.com/feed.xspf"))

        assertFalse(RoomDjRepository.isPlaylistStreamUrl("https://cdn.example.com/track.mp3?v=2"))
        assertFalse(RoomDjRepository.isPlaylistStreamUrl("https://radio.example.com:8000/stream"))
    }

    @Test
    fun resolvePlayableStreamUrl_preservesLocalPaths() = runBlocking {
        val localPath = "/data/user/0/com.aistudio.morganchat.kmpzqx/cache/music_track1.mp3"
        assertEquals(localPath, RoomDjRepository.resolvePlayableStreamUrl("  $localPath  "))
    }

    @Test
    fun resolvePlayableStreamUrl_skipsVaultStaticHttpsUrl() = runBlocking {
        val vaultUrl = "https://f005.backblazeb2.com/file/morgan/music/track_1.mp3"
        assertEquals(
            vaultUrl,
            RoomDjRepository.resolvePlayableStreamUrl(vaultUrl, DjSourceType.VAULT)
        )
    }

    @Test
    fun cacheFileNameForTrack_handlesVaultAudiusAndRadio() {
        val vaultTrack = DjTrack("abc/123", "Song", "Artist", "", "https://example.com/a.mp3", DjSourceType.VAULT)
        val audiusTrack = DjTrack("xyz:99", "Beat", "Producer", "", "https://api.audius.co/v1/tracks/xyz/stream", DjSourceType.AUDIUS)
        val radioTrack = DjTrack("r1", "FM", "Live", "", "https://stream.example.com/live", DjSourceType.RADIO)

        assertEquals("music_abc_123.mp3", RoomDjRepository.cacheFileNameForTrack(vaultTrack))
        assertEquals("audius_xyz_99.mp3", RoomDjRepository.cacheFileNameForTrack(audiusTrack))
        assertEquals("", RoomDjRepository.cacheFileNameForTrack(radioTrack))
    }

    @Test
    fun audioMixingCycleFor_returnsSinglePlayCycleForAllSources() {
        assertEquals(1, VoiceCallManager.audioMixingCycleFor(DjSourceType.RADIO))
        assertEquals(1, VoiceCallManager.audioMixingCycleFor(DjSourceType.AUDIUS))
        assertEquals(1, VoiceCallManager.audioMixingCycleFor(DjSourceType.VAULT))
    }

    @Test
    fun soloPlaybackState_seekabilityAndStatusFlags() {
        val song = DjTrack(
            id = "track-1",
            title = "Test Song",
            subtitle = "Artist",
            streamUrl = "https://cdn.example.com/song.mp3",
            sourceType = DjSourceType.VAULT,
            durationSec = 180
        )
        val radio = DjTrack(
            id = "radio-1",
            title = "Live FM",
            subtitle = "FM",
            streamUrl = "https://stream.example.com/live",
            sourceType = DjSourceType.RADIO
        )

        val playingSong = SoloPlaybackState(
            activeTrack = song,
            status = DjPlaybackStatus.PLAYING,
            durationMs = 180_000L
        )
        assertTrue(playingSong.isActive)
        assertTrue(playingSong.isPlaying)
        assertTrue(playingSong.isSeekable)

        val pausedSong = playingSong.copy(status = DjPlaybackStatus.PAUSED)
        assertTrue(pausedSong.isActive)
        assertFalse(pausedSong.isPlaying)
        assertTrue(pausedSong.isSeekable)

        val liveRadio = SoloPlaybackState(
            activeTrack = radio,
            status = DjPlaybackStatus.PLAYING,
            durationMs = 180_000L
        )
        assertTrue(liveRadio.isActive)
        assertFalse(liveRadio.isSeekable)
    }

    @Test
    fun voiceCallManager_channelSanitizationAndAgoraUidAreDeterministic() {
        assertEquals("ludo_AB12CD", VoiceCallManager.ludoChannelId(" ab12cd "))
        assertEquals("chat_group_1_2", VoiceCallManager.chatChannelId("group:1/2"))
        val uid1 = VoiceCallManager.toAgoraUid("jbycNE0K3rT07ZJvW8fksmkRyUz2")
        val uid2 = VoiceCallManager.toAgoraUid("jbycNE0K3rT07ZJvW8fksmkRyUz2")
        assertTrue(uid1 > 0)
        assertEquals(uid1, uid2)
    }

    @Test
    fun adaptiveAudioQualityPolicy_hysteresisStepsDownAndUpWithoutFlicker() {
        var tracker = AdaptiveQualityTrackerState(mode = AudioQualityMode.AUTO)
        assertEquals(AppliedAudioTier.HIGH, tracker.appliedTier)

        // T=1000: Poor network detected (quality = 3) -> starts timer, remains HIGH
        tracker = AdaptiveAudioQualityPolicy.evaluate(tracker, worstValidQuality = 3, nowMs = 1_000L)
        assertEquals(AppliedAudioTier.HIGH, tracker.appliedTier)
        assertTrue(tracker.isWeakNetwork)

        // T=4000 (3s elapsed < 4s threshold): still HIGH
        tracker = AdaptiveAudioQualityPolicy.evaluate(tracker, worstValidQuality = 4, nowMs = 4_000L)
        assertEquals(AppliedAudioTier.HIGH, tracker.appliedTier)

        // Brief recovery at T=4500 resets degraded timer (flicker immunity)
        tracker = AdaptiveAudioQualityPolicy.evaluate(tracker, worstValidQuality = 1, nowMs = 4_500L)
        assertEquals(AppliedAudioTier.HIGH, tracker.appliedTier)
        assertFalse(tracker.isWeakNetwork)

        // Sustained poor network starting T=10_000 -> steps down at T=14_000 (4s)
        tracker = AdaptiveAudioQualityPolicy.evaluate(tracker, worstValidQuality = 3, nowMs = 10_000L)
        assertEquals(AppliedAudioTier.HIGH, tracker.appliedTier)
        tracker = AdaptiveAudioQualityPolicy.evaluate(tracker, worstValidQuality = 3, nowMs = 14_000L)
        assertEquals(AppliedAudioTier.STANDARD, tracker.appliedTier)
        assertTrue(tracker.isWeakNetwork)

        // Network turns GOOD at T=20_000 -> stays STANDARD until 10s (T=30_000)
        tracker = AdaptiveAudioQualityPolicy.evaluate(tracker, worstValidQuality = 2, nowMs = 20_000L)
        assertEquals(AppliedAudioTier.STANDARD, tracker.appliedTier)
        assertFalse(tracker.isWeakNetwork)

        tracker = AdaptiveAudioQualityPolicy.evaluate(tracker, worstValidQuality = 1, nowMs = 29_999L)
        assertEquals(AppliedAudioTier.STANDARD, tracker.appliedTier)

        tracker = AdaptiveAudioQualityPolicy.evaluate(tracker, worstValidQuality = 1, nowMs = 30_000L)
        assertEquals(AppliedAudioTier.HIGH, tracker.appliedTier)
    }

    @Test
    fun adaptiveAudioQualityPolicy_manualOverridesIgnoreNetworkState() {
        val manualHigh = AdaptiveAudioQualityPolicy.evaluate(
            AdaptiveQualityTrackerState(mode = AudioQualityMode.HIGH, appliedTier = AppliedAudioTier.HIGH),
            worstValidQuality = 5,
            nowMs = 60_000L
        )
        assertEquals(AppliedAudioTier.HIGH, manualHigh.appliedTier)
        assertTrue(manualHigh.isWeakNetwork)

        val manualStandard = AdaptiveAudioQualityPolicy.evaluate(
            AdaptiveQualityTrackerState(mode = AudioQualityMode.STANDARD, appliedTier = AppliedAudioTier.STANDARD),
            worstValidQuality = 1,
            nowMs = 60_000L
        )
        assertEquals(AppliedAudioTier.STANDARD, manualStandard.appliedTier)
        assertFalse(manualStandard.isWeakNetwork)
    }
}
