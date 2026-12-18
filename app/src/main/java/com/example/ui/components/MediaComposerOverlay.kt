package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.ui.PendingMediaDraft

/**
 * Compatibility entry point delegating to [MediaPreviewOverlay] / [PhotoPreviewScreen]
 * without wrapping in a Compose `Dialog` window so insets and the Send button remain
 * consistent on every Android version and OEM.
 */
@Composable
fun MediaComposerOverlay(
    items: List<PendingMediaDraft>,
    recipientTitle: String,
    initialCaption: String = "",
    isSending: Boolean = false,
    onRemoveAt: (Int) -> Unit,
    onAddMore: () -> Unit,
    onDismiss: () -> Unit,
    onSend: (List<PendingMediaDraft>, String) -> Unit,
    modifier: Modifier = Modifier
) {
    MediaPreviewOverlay(
        items = items,
        recipientTitle = recipientTitle,
        initialCaption = initialCaption,
        isSending = isSending,
        mode = PhotoPreviewMode.COMPOSE,
        onRemoveAt = onRemoveAt,
        onAddMore = onAddMore,
        onDismiss = onDismiss,
        onSend = onSend,
        modifier = modifier
    )
}
