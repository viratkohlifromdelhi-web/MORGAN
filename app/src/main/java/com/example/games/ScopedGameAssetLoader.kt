package com.example.games

import android.content.Context
import android.os.Process
import android.util.Log
import com.example.chess.ChessBoardCache
import com.example.chess.ChessBoardTheme
import com.example.chess.ChessBoardThemePrefs
import com.example.chess.ChessEngineHelper
import com.example.chess.ChessPieceSpriteCache
import com.example.chess.ChessPieceType
import com.example.chess.ChessSide
import com.example.data.FeedbackManager
import com.example.dots.DotsBoardTheme
import com.example.dots.DotsBoardThemePrefs
import com.example.dots.DotsGridSize
import com.example.ludo.ClassicArenaPawnSpriteCache
import com.example.ludo.LudoBoardThemePrefs
import com.example.ludo.LudoEngine
import com.example.ludo.LudoUniversalFairnessGuard
import com.example.snakes.SnakesBoardCache
import com.example.snakes.SnakesBoardTheme
import com.example.snakes.SnakesBoardThemePrefs
import com.example.snakes.SnakesPawnSpriteCache
import com.example.snakes.SnakesSeat
import com.example.ui.components.MorganGifImageLoader
import com.example.ui.components.MorganImageRequests
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class MorganGameKind(
    val displayTitle: String,
    val subtitle: String
) {
    CHESS("Chess Arena", "Tournament Green board & Neo pieces"),
    LUDO("Ludo Arena", "4-seat pawns, board & dice audio"),
    SNAKES("Snakes & Ladders", "Royal board, serpents & sculpted pawns"),
    DOTS("Dots & Boxes", "Precision grid & tactile audio"),
    TRUTH_DARE("Truth & Dare", "Spin wheel, avatars & party audio"),
    TICTACTOE("Tic Tac Toe", "3×3 & 5×5 series arena")
}

/**
 * Strictly game-scoped asset loader & memory teardown manager.
 *
 * Ensures ZERO game bitmaps, piece sprites, or 48 kHz SoundPool banks are loaded during app
 * cold start. Instead, ONLY the selected game's assets are prepared off-main-thread during the
 * pre-game [GamePrepOverlay] countdown, and [release] tears them down cleanly upon exit.
 */
object ScopedGameAssetLoader {
    private const val TAG = "ScopedGameAssetLoader"

    suspend fun prepare(
        context: Context,
        kind: MorganGameKind,
        participantAvatarUrls: List<String> = emptyList(),
        onProgress: (Float, String) -> Unit
    ) {
        val appCtx = context.applicationContext
        val dm = appCtx.resources.displayMetrics
        val boardPx = (minOf(dm.widthPixels, dm.heightPixels) - (24 * dm.density).toInt())
            .coerceIn(512, 1080)

        when (kind) {
            MorganGameKind.CHESS -> {
                onProgress(0.18f, "Warming chess rules & clock…")
                withContext(Dispatchers.Default) {
                    runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT) }
                    runCatching { ChessBoardThemePrefs.init(appCtx) }
                    runCatching { ChessEngineHelper.INITIAL_FEN }
                }
                onProgress(0.42f, "Rendering 12 Neo piece sprites…")
                withContext(Dispatchers.Default) {
                    runCatching {
                        ChessSide.entries.forEach { side ->
                            ChessPieceType.entries.forEach { pieceType ->
                                ChessPieceSpriteCache.getSprite(pieceType, side, 256)
                                ChessPieceSpriteCache.getSprite(pieceType, side, 96)
                            }
                        }
                    }.onFailure { Log.w(TAG, "Chess sprite load failed: ${it.message}") }
                }
                onProgress(0.76f, "Baking Tournament Green board…")
                withContext(Dispatchers.Default) {
                    runCatching {
                        val activeTheme = ChessBoardThemePrefs.selectedTheme.value
                        ChessBoardCache.getOrCreate(boardPx, activeTheme, isFlipped = false)
                        ChessBoardCache.getOrCreate(boardPx, activeTheme, isFlipped = true)
                        if (activeTheme != ChessBoardTheme.TOURNAMENT_GREEN) {
                            ChessBoardCache.getOrCreate(boardPx, ChessBoardTheme.TOURNAMENT_GREEN, isFlipped = false)
                        }
                    }.onFailure { Log.w(TAG, "Chess board bake failed: ${it.message}") }
                }
                onProgress(0.92f, "Loading chess move & capture audio…")
                withContext(Dispatchers.IO) {
                    runCatching { GameHaptics.warmUp(appCtx) }
                    runCatching { GameSoundEngine.warmUp(appCtx) }
                    runCatching { FeedbackManager.ensureSoundPoolLoadedAsync(appCtx) }
                }
                onProgress(1f, "Chess board ready")
            }

            MorganGameKind.LUDO -> {
                onProgress(0.22f, "Preparing Ludo board geometry…")
                withContext(Dispatchers.Default) {
                    runCatching { LudoBoardThemePrefs.init(appCtx) }
                    runCatching { LudoEngine.OUTER_LOOP.size }
                    runCatching { LudoUniversalFairnessGuard::class.java }
                }
                onProgress(0.60f, "Sculpting 4-seat pawn sprites…")
                withContext(Dispatchers.Default) {
                    runCatching {
                        for (seat in 0..3) {
                            ClassicArenaPawnSpriteCache.getSprite(seat)
                        }
                    }.onFailure { Log.w(TAG, "Ludo sprite load failed: ${it.message}") }
                }
                onProgress(0.90f, "Loading dice & capture SFX…")
                withContext(Dispatchers.IO) {
                    runCatching { GameHaptics.warmUp(appCtx) }
                    runCatching { GameSoundEngine.warmUp(appCtx) }
                    runCatching { FeedbackManager.ensureSoundPoolLoadedAsync(appCtx) }
                }
                onProgress(1f, "Ludo arena ready")
            }

            MorganGameKind.SNAKES -> {
                onProgress(0.20f, "Preparing royal board palette…")
                withContext(Dispatchers.Default) {
                    runCatching { SnakesBoardThemePrefs.init(appCtx) }
                }
                onProgress(0.48f, "Sculpting 4-seat pawns…")
                withContext(Dispatchers.Default) {
                    runCatching {
                        SnakesSeat.entries.forEach { seat ->
                            SnakesPawnSpriteCache.getSprite(seat)
                        }
                    }.onFailure { Log.w(TAG, "Snakes pawn load failed: ${it.message}") }
                }
                onProgress(0.80f, "Baking Snakes & Ladders board…")
                withContext(Dispatchers.Default) {
                    runCatching {
                        val theme = SnakesBoardThemePrefs.selectedTheme.value
                        SnakesBoardCache.getOrRender(boardPx, theme)
                        if (theme != SnakesBoardTheme.CLASSIC_MINT) {
                            SnakesBoardCache.getOrRender(boardPx, SnakesBoardTheme.CLASSIC_MINT)
                        }
                    }.onFailure { Log.w(TAG, "Snakes board bake failed: ${it.message}") }
                }
                onProgress(0.94f, "Loading ladder & serpent SFX…")
                withContext(Dispatchers.IO) {
                    runCatching { GameHaptics.warmUp(appCtx) }
                    runCatching { GameSoundEngine.warmUp(appCtx) }
                    runCatching { FeedbackManager.ensureSoundPoolLoadedAsync(appCtx) }
                }
                onProgress(1f, "Board ready")
            }

            MorganGameKind.DOTS -> {
                onProgress(0.35f, "Configuring Dots & Boxes grid…")
                withContext(Dispatchers.Default) {
                    runCatching { DotsBoardThemePrefs.init(appCtx) }
                    runCatching { DotsBoardTheme.entries }
                    runCatching { DotsGridSize.entries }
                }
                onProgress(0.82f, "Loading line & claim audio…")
                withContext(Dispatchers.IO) {
                    runCatching { GameHaptics.warmUp(appCtx) }
                    runCatching { GameSoundEngine.warmUp(appCtx) }
                    runCatching { FeedbackManager.ensureSoundPoolLoadedAsync(appCtx) }
                }
                onProgress(1f, "Grid ready")
            }

            MorganGameKind.TRUTH_DARE -> {
                onProgress(0.25f, "Calibrating spin wheel geometry…")
                withContext(Dispatchers.Default) {
                    // Warm wheel trigonometry lookup
                    runCatching {
                        var acc = 0.0
                        for (i in 0 until 12) acc += kotlin.math.sin(i * 0.5)
                        acc
                    }
                }
                onProgress(0.58f, "Caching participant avatars…")
                withContext(Dispatchers.IO) {
                    val urls = participantAvatarUrls
                        .map { it.trim() }
                        .filter { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
                        .distinct()
                        .take(12)
                    if (urls.isNotEmpty()) {
                        val loader = MorganGifImageLoader.get(appCtx)
                        urls.forEach { url ->
                            runCatching {
                                loader.execute(
                                    MorganImageRequests.buildAvatarRequest(
                                        context = appCtx,
                                        url = url,
                                        bucketPx = MorganImageRequests.AVATAR_SMALL_PX
                                    )
                                )
                            }
                        }
                    }
                }
                onProgress(0.88f, "Loading peg-tick & chime SFX…")
                withContext(Dispatchers.IO) {
                    runCatching { GameHaptics.warmUp(appCtx) }
                    runCatching { GameSoundEngine.warmUp(appCtx) }
                    runCatching { FeedbackManager.ensureSoundPoolLoadedAsync(appCtx) }
                }
                onProgress(1f, "Wheel ready")
            }

            MorganGameKind.TICTACTOE -> {
                onProgress(0.35f, "Preparing Tic Tac Toe rules…")
                withContext(Dispatchers.Default) {
                    runCatching { com.example.tictactoe.TicTacToeEngine.winningLines(3, 3) }
                    runCatching { com.example.tictactoe.TicTacToeEngine.winningLines(5, 4) }
                    runCatching { com.example.chess.ChessClockEngine.ensureSyncStarted() }
                }
                onProgress(0.84f, "Loading mark & series audio…")
                withContext(Dispatchers.IO) {
                    runCatching { GameHaptics.warmUp(appCtx) }
                    runCatching { GameSoundEngine.warmUp(appCtx) }
                    runCatching { FeedbackManager.ensureSoundPoolLoadedAsync(appCtx) }
                }
                onProgress(1f, "Grid ready")
            }
        }
    }

    /**
     * Strictly tears down heavy game-specific bitmaps, piece sprites, and game SoundPool streams
     * when leaving a match or Truth & Dare session so RAM returns immediately to chat baseline.
     */
    fun release(kind: MorganGameKind) {
        when (kind) {
            MorganGameKind.CHESS -> {
                runCatching { ChessBoardCache.clear() }
                runCatching { ChessPieceSpriteCache.clear() }
            }
            MorganGameKind.LUDO -> {
                runCatching { ClassicArenaPawnSpriteCache.clear() }
            }
            MorganGameKind.SNAKES -> {
                runCatching { SnakesBoardCache.clear() }
                runCatching { SnakesPawnSpriteCache.clear() }
            }
            MorganGameKind.DOTS -> Unit
            MorganGameKind.TRUTH_DARE -> Unit
            MorganGameKind.TICTACTOE -> Unit
        }
        runCatching { GameSoundEngine.stopAllStreams() }
        runCatching { FeedbackManager.releaseGameAudioStreams() }
    }
}
