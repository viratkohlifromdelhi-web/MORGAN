package com.example.games

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.data.GifItem
import com.example.data.GifRepository
import com.example.data.MediaStorageService
import com.example.ui.GifPickerState
import com.example.ui.GifStickerSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Shared in-game GIF & Morgan Sticker picker bottom sheet host used by [ModernRoomChatSheet]
 * across Ludo, Snakes & Ladders, Chess, Dots & Boxes, and Strike Pitch.
 *
 * - Fetches trending/search GIFs from GIPHY via [GifRepository] when configured.
 * - Includes the full built-in Morgan kinetic Sticker pack (`sticker://id`).
 * - Supports zero-permission custom GIF upload (`image/gif`, max 8 MB) via [MediaStorageService].
 */
@Composable
fun RoomGifPickerHost(
    uploadChatId: String = "game_room_chat",
    onDismiss: () -> Unit,
    onSelectMedia: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val storageService = remember { MediaStorageService() }
    val gifRepository = remember { GifRepository() }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf(GifRepository.CATEGORY_TRENDING) }
    var items by remember { mutableStateOf<List<GifItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var isUploading by remember { mutableStateOf(false) }

    LaunchedEffect(query, selectedCategory, reloadNonce) {
        if (!gifRepository.isConfigured) {
            isLoading = false
            items = emptyList()
            errorMessage = "GIF search requires GIPHY_API_KEY in Secrets. You can still upload a GIF or send Stickers."
            return@LaunchedEffect
        }
        val trimmed = query.trim()
        if (trimmed.isNotBlank()) {
            delay(350L)
        }
        isLoading = true
        errorMessage = null
        val res = if (trimmed.isNotBlank()) {
            gifRepository.searchGifs(trimmed, forceRefresh = reloadNonce > 0)
        } else {
            gifRepository.fetchByCategory(selectedCategory, forceRefresh = reloadNonce > 0)
        }
        res.onSuccess { fetched ->
            items = fetched
            errorMessage = null
        }.onFailure { err ->
            errorMessage = err.localizedMessage ?: "Couldn't load GIFs right now."
        }
        isLoading = false
    }

    val state = remember(query, selectedCategory, items, isLoading, isUploading, errorMessage, gifRepository.isConfigured) {
        GifPickerState(
            isOpen = true,
            query = query,
            selectedCategory = selectedCategory,
            isLoading = isLoading || isUploading,
            errorMessage = errorMessage,
            isGiphyConfigured = gifRepository.isConfigured,
            items = items
        )
    }

    GifStickerSheet(
        state = state,
        onDismiss = {
            if (!isUploading) onDismiss()
        },
        onQueryChanged = { query = it },
        onSelectCategory = { cat ->
            selectedCategory = cat
            query = ""
        },
        onRetry = { reloadNonce++ },
        onSelectGif = { gif ->
            onSelectMedia(gif.url)
        },
        onUploadCustomGifUri = { uri ->
            if (isUploading) return@GifStickerSheet
            scope.launch {
                isUploading = true
                errorMessage = null
                val uploadedUrl = uploadRoomGif(context, storageService, uploadChatId, uri)
                isUploading = false
                if (uploadedUrl != null) {
                    onSelectMedia(uploadedUrl)
                } else {
                    errorMessage = "Couldn't upload GIF (max 8 MB). Please try another file."
                }
            }
        }
    )
}

private suspend fun uploadRoomGif(
    context: Context,
    storageService: MediaStorageService,
    chatId: String,
    uri: Uri
): String? = withContext(Dispatchers.IO) {
    val maxBytes = 8L * 1024L * 1024L
    val safeChatId = chatId.ifBlank { "game_room_chat" }
        .replace(Regex("[^a-zA-Z0-9_-]"), "_")
    val fileName = "room_gif_${System.currentTimeMillis()}.gif"
    val tempFile = java.io.File(context.cacheDir, "tmp_$fileName")
    try {
        val copiedBytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                tempFile.outputStream().use { out ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > maxBytes) return@use -1L
                        out.write(buffer, 0, read)
                    }
                    total
                }
            } ?: -1L
        }.getOrDefault(-1L)
        if (copiedBytes <= 0L) return@withContext null

        storageService.uploadFileStream(
            chatId = safeChatId,
            objectPath = "chats/$safeChatId/$fileName",
            file = tempFile,
            contentType = "image/gif"
        ).getOrNull()?.publicUrl
    } finally {
        runCatching { if (tempFile.exists()) tempFile.delete() }
    }
}
