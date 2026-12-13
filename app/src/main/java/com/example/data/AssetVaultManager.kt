package com.example.data

import android.content.Context
import android.os.Process
import android.util.Log
import com.example.BuildConfig
import com.example.ui.components.MorganGifImageLoader
import com.example.ui.components.MorganVideoCache
import java.io.File
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lightweight Install-Once Asset Vault & Offline Storage Manager.
 *
 * Strictly avoids pre-baking game boards, piece sprites, or 48 kHz SoundPool banks during
 * app startup — all game assets load strictly on-demand via [com.example.games.ScopedGameAssetLoader]
 * during the pre-game prep countdown and are torn down on game exit.
 */
object AssetVaultManager {
    private const val TAG = "AssetVaultManager"
    private const val PREFS_NAME = "morgan_asset_vault_v1"
    private const val KEY_VAULT_VERSION = "asset_vault_version"
    private const val VAULT_DIR_NAME = "asset_vault"

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, t ->
            Log.w(TAG, "Vault background task caught: ${t.message}")
        }
    )

    @Volatile
    private var warmUpStarted = false

    fun vaultDirectory(context: Context): File =
        File(context.applicationContext.filesDir, VAULT_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    /**
     * Performs ONLY tiny post-idle housekeeping (recording `BuildConfig.VERSION_CODE` and removing
     * stray `.tmp` files). Zero game board bitmaps, zero sprites, zero SoundPool loading at startup.
     */
    fun ensureVaultReady(context: Context, immediate: Boolean = false) {
        if (warmUpStarted) return
        synchronized(this) {
            if (warmUpStarted) return
            warmUpStarted = true
        }
        val appCtx = context.applicationContext
        val initialDelayMs = if (immediate) 0L else 1_600L

        scope.launch(Dispatchers.IO) {
            if (initialDelayMs > 0L) delay(initialDelayMs)
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedVersion = prefs.getInt(KEY_VAULT_VERSION, -1)
            val vaultDir = vaultDirectory(appCtx)
            if (savedVersion != BuildConfig.VERSION_CODE) {
                runCatching {
                    vaultDir.listFiles()?.forEach { child ->
                        if (child.name.endsWith(".tmp")) child.delete()
                    }
                    prefs.edit().putInt(KEY_VAULT_VERSION, BuildConfig.VERSION_CODE).apply()
                }
            }
        }
    }

    /**
     * Computes combined size of:
     * - `morgan_cache` (local chat/message/user JSON snapshots)
     * - `morgan_media_cache` (250 MB Coil image/avatar disk cache)
     * - `morgan_av_cache` (150 MB local voice-note & video file cache)
     * - `video_cache` (Media3 streaming cache)
     * - SFX & vault directories
     */
    suspend fun computeOfflineStorageBytes(context: Context): Long = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val mediaBytes = MorganGifImageLoader.diskCacheSizeBytes(appCtx)
        val avBytes = MediaFileCache.diskSizeBytes(appCtx)
        val videoBytes = MorganVideoCache.diskSizeBytes(appCtx)
        val sfxBytes = runCatching {
            val dir = FeedbackManager.sfxVaultDir(appCtx)
            if (!dir.exists()) 0L else dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
        val snapshotBytes = OfflineSnapshotStore.snapshotDirectoryBytes(appCtx)
        val vaultBytes = runCatching {
            val dir = vaultDirectory(appCtx)
            if (!dir.exists()) 0L else dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
        mediaBytes + avBytes + videoBytes + sfxBytes + snapshotBytes + vaultBytes
    }

    /**
     * Clears downloaded media caches (`morgan_media_cache`, `morgan_av_cache`, `video_cache`, and
     * stray temp files in `cacheDir`) while preserving Firebase login, Firestore persistent database,
     * and `morgan_cache/chats_index.json` so chats remain instant.
     */
    suspend fun clearTempCaches(context: Context): Long = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        MorganGifImageLoader.clearTempDiskAndMemoryCache(appCtx)
        MediaFileCache.clearCache(appCtx)
        MorganVideoCache.clearCache(appCtx)
        runCatching {
            appCtx.cacheDir.listFiles()?.forEach { child ->
                if (child.name.startsWith("voice_note_") || child.name.startsWith("media_tmp_") || child.name.startsWith("voice_")) {
                    child.deleteRecursively()
                }
            }
        }
        computeOfflineStorageBytes(appCtx)
    }
}
