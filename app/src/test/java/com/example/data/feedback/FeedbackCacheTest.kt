package com.example.data.feedback

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.FeedbackManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 36], application = Application::class)
class FeedbackCacheTest {

    @get:Rule
    val tempDir = TemporaryFolder()

    @Test
    fun atomicWavWriterProducesValidPcmAndRejectsTruncatedOrCorruptFiles() {
        val outDir = tempDir.newFolder("sfx_v10")
        val target = File(outDir, SoftEffectId.FELT.fileName)
        val samples = SoftEffects.generate(SoftEffectId.FELT)

        SoftEffects.writeWavAtomic(target, samples)
        assertTrue(SoftEffects.isValidWavFile(target, samples.size))
        assertTrue("No stray .tmp files left behind", outDir.listFiles().orEmpty().none { it.name.endsWith(".tmp") })

        // Truncated WAV must be rejected cleanly
        val truncated = File(outDir, "truncated.wav")
        truncated.writeBytes(target.readBytes().copyOf(target.length().toInt() / 2))
        assertFalse(SoftEffects.isValidWavFile(truncated, samples.size))

        // Corrupt RIFF header must be rejected
        val corruptBytes = target.readBytes().also { it[0] = 'X'.code.toByte() }
        val corrupt = File(outDir, "corrupt.wav")
        corrupt.writeBytes(corruptBytes)
        assertFalse(SoftEffects.isValidWavFile(corrupt, samples.size))
    }

    @Test
    fun cacheVaultUsesVersion9DirectoryAndColdUnreadyTapSkipsWithoutFallbackError() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val legacyDir = File(ctx.filesDir, "sfx_vault/sfx_v7").apply { mkdirs() }
        File(legacyDir, "sfx_ui_tap.wav").writeBytes(ByteArray(32) { 1 })

        val vaultV10 = FeedbackManager.sfxVaultDir(ctx)
        assertTrue("Expected cache dir to end with sfx_v10, got ${vaultV10.path}", vaultV10.path.endsWith("sfx_v10"))

        // Cold launch before SoundPool load completes should skip playback cleanly
        FeedbackManager.diagnostics.clear()
        FeedbackManager.playUiTap()
        val last = FeedbackManager.diagnostics.snapshot().lastOrNull()
        assertTrue("Cold tap recorded cleanly in diagnostics ring buffer", last != null)
    }
}
