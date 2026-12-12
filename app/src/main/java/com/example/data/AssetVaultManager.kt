package com.example.data

import android.content.Context
import android.util.Log
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.BuildConfig
import com.example.chess.ChessBoardCache
import com.example.chess.ChessBoardTheme
import com.example.chess.ChessEngineHelper
import com.example.chess.ChessPieceSpriteCache
import com.example.chess.ChessPieceType
import com.example.chess.ChessSide
import com.example.ludo.ClassicArenaPawnSpriteCache
import com.example.ludo.LudoUniversalFairnessGuard
import com.example.snakes.SnakesBoardCache
import com.example.snakes.SnakesBoardTheme
import com.example.snakes.SnakesPawnSpriteCache
import com.example.snakes.SnakesSeat
import com.example.ui.components.ChatWallpaperCache
import com.example.ui.components.MorganGifImageLoader
import com.example.ui.components.MorganVideoCache
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Install-Once Asset Vault & Background Pre-Warming Coordinator.
 *
 * Tracks `asset_vault_version = BuildConfig.VERSION_CODE` in SharedPreferences and manages
 * persistent pre-baked assets in `context.filesDir/asset_vault/` so heavy game boards, piece
 * sprites, 48 kHz audio banks, chat wallpaper, and sticker packs are prepared ONCE and never
 * re-downloaded or synchronously computed on the UI thread.
 */
object AssetVaultManager {
    private const val TAG = "AssetVaultManager"
    private const val PREFS_NAME = "morgan_asset_vault_v1"
    private const val KEY_VAULT_VERSION = "asset_vault_version"
    private const val KEY_STICKERS_VAULTED = "stickers_vaulted_v1"
    private const val VAULT_DIR_NAME = "asset_vault"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var warmUpStarted = false

    fun vaultDirectory(context: Context): File =
        File(context.applicationContext.filesDir, VAULT_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    /**
     * Kicks off low-priority, non-blocking background warm-up once per app process:
     * 1. Records/upgrades `asset_vault_version = BuildConfig.VERSION_CODE`
     * 2. Ensures persistent `sfx_vault/sfx_v7` + `SoundPool` handles are ready
     * 3. Decodes Midnight Carnival chat wallpaper off-main-thread
     * 4. Pre-bakes Ludo, Snakes & Ladders, and Chess sprites & default board on Dispatchers.Default
     * 5. Install-once pre-fetches any remote sticker/reaction URLs into the permanent 250 MB Coil cache
     * 6. Lazily warms chess engine & Ludo fairness guard classes to prevent first-move JIT hiccups
     */
    fun ensureVaultReady(context: Context) {
        if (warmUpStarted) return
        synchronized(this) {
            if (warmUpStarted) return
            warmUpStarted = true
        }
        val appCtx = context.applicationContext

        // Priority 0 (immediate IO): Persistent 48 kHz audio vault + Midnight Carnival wallpaper
        scope.launch(Dispatchers.IO) {
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedVersion = prefs.getInt(KEY_VAULT_VERSION, -1)
            val vaultDir = vaultDirectory(appCtx)
            if (savedVersion != BuildConfig.VERSION_CODE) {
                runCatching {
                    // Clean up any stale versioned scratch files while keeping permanent media/sfx intact
                    vaultDir.listFiles()?.forEach { child ->
                        if (child.name.endsWith(".tmp")) child.delete()
                    }
                    prefs.edit().putInt(KEY_VAULT_VERSION, BuildConfig.VERSION_CODE).apply()
                }
            }

            runCatching { FeedbackManager.init(appCtx) }
            runCatching { ChatWallpaperCache.warmUp(appCtx) }
        }

        // Priority 1 (idle Default after initial frame settles): Game sprites, default board & engine JIT warm-up
        scope.launch(Dispatchers.Default) {
            delay(650L)
            runCatching {
                for (seat in 0..3) {
                    ClassicArenaPawnSpriteCache.getSprite(seat)
                }
            }.onFailure { Log.d(TAG, "Ludo sprite warm-up skipped: ${it.message}") }

            runCatching {
                SnakesSeat.entries.forEach { seat ->
                    SnakesPawnSpriteCache.getSprite(seat)
                }
                // Warm default Classic Mint board at crisp standard width
                val dm = appCtx.resources.displayMetrics
                val boardPx = (minOf(dm.widthPixels, dm.heightPixels) - (24 * dm.density).toInt())
                    .coerceIn(512, 1080)
                SnakesBoardCache.getOrRender(boardPx, SnakesBoardTheme.CLASSIC_MINT)
            }.onFailure { Log.d(TAG, "Snakes board warm-up skipped: ${it.message}") }

            runCatching {
                ChessSide.entries.forEach { side ->
                    ChessPieceType.entries.forEach { pieceType ->
                        ChessPieceSpriteCache.getSprite(pieceType, side, 256)
                        ChessPieceSpriteCache.getSprite(pieceType, side, 96)
                    }
                }
                val dm = appCtx.resources.displayMetrics
                val chessBoardPx = (minOf(dm.widthPixels, dm.heightPixels) - (24 * dm.density).toInt())
                    .coerceIn(512, 1080)
                ChessBoardCache.getOrCreate(chessBoardPx, ChessBoardTheme.TOURNAMENT_GREEN, isFlipped = false)
            }.onFailure { Log.d(TAG, "Chess sprite warm-up skipped: ${it.message}") }

            // Touch game rules helpers lazily off main thread so first move has zero class-init hitch
            runCatching {
                ChessEngineHelper.INITIAL_FEN
                LudoUniversalFairnessGuard::class.java
            }
        }

        // Priority 2 (install-once remote sticker/GIF prefetch into 250 MB Coil cache, concurrency capped at 3)
        scope.launch(Dispatchers.IO) {
            delay(1_200L)
            prefetchBuiltInStickersOnce(appCtx)
        }
    }

    private suspend fun prefetchBuiltInStickersOnce(appCtx: Context) {
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_STICKERS_VAULTED, false)) return
        val remoteUrls = MediaStorageService.BUILT_IN_REACTIONS
            .map { it.url }
            .filter { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
            .distinct()
        if (remoteUrls.isEmpty()) {
            prefs.edit().putBoolean(KEY_STICKERS_VAULTED, true).apply()
            return
        }
        if (!NetworkMonitor.isOnline.value) return
        val imageLoader = MorganGifImageLoader.get(appCtx)
        val semaphore = Semaphore(3)
        val results = remoteUrls.map { url ->
            scope.async {
                semaphore.withPermit {
                    runCatching {
                        val req = ImageRequest.Builder(appCtx)
                            .data(url)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .memoryCachePolicy(CachePolicy.DISABLED)
                            .build()
                        imageLoader.execute(req)
                        true
                    }.getOrDefault(false)
                }
            }
        }.awaitAll()
        if (results.all { it }) {
            prefs.edit().putBoolean(KEY_STICKERS_VAULTED, true).apply()
        }
    }

    /**
     * Computes total size of cached offline media, video cache, audio vault, and local snapshots.
     */
    suspend fun computeOfflineStorageBytes(context: Context): Long = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val mediaBytes = MorganGifImageLoader.diskCacheSizeBytes(appCtx)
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
        mediaBytes + videoBytes + sfxBytes + snapshotBytes + vaultBytes
    }

    /**
     * Safely clears temporary media & video caches without touching Firebase login,
     * Firestore persistent database, audio SFX vault, or OfflineSnapshotStore chats.
     */
    suspend fun clearTempCaches(context: Context): Long = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        MorganGifImageLoader.clearTempDiskAndMemoryCache(appCtx)
        MorganVideoCache.clearCache(appCtx)
        // Clear any stray temp files in app cacheDir (never touch filesDir snapshots/auth)
        runCatching {
            appCtx.cacheDir.listFiles()?.forEach { child ->
                if (child.name.startsWith("voice_note_") || child.name.startsWith("media_tmp_")) {
                    child.deleteRecursively()
                }
            }
        }
        computeOfflineStorageBytes(appCtx)
    }
}
