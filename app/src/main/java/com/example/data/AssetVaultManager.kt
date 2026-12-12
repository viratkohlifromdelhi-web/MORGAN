package com.example.data

import android.content.Context
import android.os.Process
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
 * sprites, 48 kHz audio banks, chat wallpaper, and sticker packs are prepared ONCE on a
 * low-priority background thread (`Process.THREAD_PRIORITY_BACKGROUND`) strictly AFTER Frame 1
 * settles — never competing with cold start.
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
     * Kicks off low-priority (`THREAD_PRIORITY_BACKGROUND`), non-blocking background warm-up once
     * per app process:
     * 1. Records/upgrades `asset_vault_version = BuildConfig.VERSION_CODE`
     * 2. Lazily loads `SoundPool` 48 kHz SFX banks via [FeedbackManager.ensureSoundPoolLoadedAsync]
     * 3. Decodes Midnight Carnival chat wallpaper off-main-thread
     * 4. Pre-bakes all 4 games (Ludo, Chess both orientations + 12 Neo sprites, Snakes & Ladders,
     *    Dots & Boxes) on a low-priority background thread so it never steals CPU from UI frames
     * 5. Install-once pre-fetches any remote sticker/reaction URLs into the permanent 250 MB Coil cache
     *
     * Pass `immediate = true` when invoked after the post-idle orchestrator delay or when the user
     * enters Games Hub early.
     */
    fun ensureVaultReady(context: Context, immediate: Boolean = false) {
        if (warmUpStarted) return
        synchronized(this) {
            if (warmUpStarted) return
            warmUpStarted = true
        }
        val appCtx = context.applicationContext
        val initialDelayMs = if (immediate) 0L else 1_600L

        // Priority 0 (low-priority background IO): Vault housekeeping + SoundPool + Midnight Carnival wallpaper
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

            runCatching { ChatWallpaperCache.warmUp(appCtx) }
            runCatching { FeedbackManager.ensureSoundPoolLoadedAsync(appCtx) }
        }

        // Priority 1 (low-priority background CPU): Pre-bake all 4 games' boards, sprites & engines
        scope.launch(Dispatchers.Default) {
            if (initialDelayMs > 0L) delay(initialDelayMs)
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
            val dm = appCtx.resources.displayMetrics
            val boardPx = (minOf(dm.widthPixels, dm.heightPixels) - (24 * dm.density).toInt())
                .coerceIn(512, 1080)

            // 1. Ludo: pre-bake 4-seat sculpted pawn sprites & warm board geometry/fairness guard
            runCatching {
                for (seat in 0..3) {
                    ClassicArenaPawnSpriteCache.getSprite(seat)
                }
                com.example.ludo.LudoEngine.OUTER_LOOP.size
                LudoUniversalFairnessGuard::class.java
            }.onFailure { Log.d(TAG, "Ludo sprite warm-up skipped: ${it.message}") }

            // 2. Chess: pre-bake all 12 Neo piece sprites (board + captured sizes) & Tournament Green board (both sides)
            runCatching {
                ChessSide.entries.forEach { side ->
                    ChessPieceType.entries.forEach { pieceType ->
                        ChessPieceSpriteCache.getSprite(pieceType, side, 256)
                        ChessPieceSpriteCache.getSprite(pieceType, side, 96)
                    }
                }
                ChessBoardCache.getOrCreate(boardPx, ChessBoardTheme.TOURNAMENT_GREEN, isFlipped = false)
                ChessBoardCache.getOrCreate(boardPx, ChessBoardTheme.TOURNAMENT_GREEN, isFlipped = true)
                ChessEngineHelper.INITIAL_FEN
            }.onFailure { Log.d(TAG, "Chess sprite/board warm-up skipped: ${it.message}") }

            // 3. Snakes & Ladders: pre-bake 4-seat pawns & Classic Mint static board ImageBitmap
            runCatching {
                SnakesSeat.entries.forEach { seat ->
                    SnakesPawnSpriteCache.getSprite(seat)
                }
                SnakesBoardCache.getOrRender(boardPx, SnakesBoardTheme.CLASSIC_MINT)
            }.onFailure { Log.d(TAG, "Snakes board warm-up skipped: ${it.message}") }

            // 4. Dots & Boxes: warm board theme & grid metadata off main thread
            runCatching {
                com.example.dots.DotsBoardTheme.entries
                com.example.dots.DotsGridSize.entries
            }.onFailure { Log.d(TAG, "Dots warm-up skipped: ${it.message}") }
        }

        // Priority 2 (install-once remote sticker/GIF prefetch into 250 MB Coil cache, concurrency capped at 3)
        scope.launch(Dispatchers.IO) {
            delay(initialDelayMs + 1_200L)
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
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
