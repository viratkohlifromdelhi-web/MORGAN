package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.zIndex
import com.example.ui.PendingMediaDraft

@Immutable
data class MediaPreviewOverlayRequest(
    val sessionKey: String,
    val items: List<PendingMediaDraft>,
    val recipientTitle: String,
    val initialCaption: String = "",
    val isSending: Boolean = false,
    val mode: PhotoPreviewMode = PhotoPreviewMode.COMPOSE,
    val onRemoveAt: (Int) -> Unit,
    val onAddMore: () -> Unit,
    val onDismiss: () -> Unit,
    val onSend: (List<PendingMediaDraft>, String) -> Unit
)

/**
 * Activity-level root overlay host for Photo / Video preview.
 * Renders directly in the main Activity's root Box (never inside a Compose `Dialog`),
 * ensuring identical WindowInsets behavior across Android 11-15+, 3-button nav, and OEMs.
 */
@Composable
fun MediaPreviewOverlay(
    items: List<PendingMediaDraft>,
    recipientTitle: String,
    initialCaption: String = "",
    isSending: Boolean = false,
    mode: PhotoPreviewMode = PhotoPreviewMode.COMPOSE,
    onRemoveAt: (Int) -> Unit = {},
    onAddMore: () -> Unit = {},
    onDismiss: () -> Unit,
    onSend: (List<PendingMediaDraft>, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    var caption by remember { mutableStateOf(initialCaption) }
    var showDiscardConfirmation by remember { mutableStateOf(false) }

    val requestDismiss = {
        if (!isSending) {
            focusManager.clearFocus(force = true)
            keyboard?.hide()
            if (mode == PhotoPreviewMode.COMPOSE && caption.isNotBlank() && caption != initialCaption) {
                showDiscardConfirmation = true
            } else {
                onDismiss()
            }
        }
    }

    BackHandler(enabled = true) {
        requestDismiss()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(100f)
            .background(Color(0xFF0B0B0C))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .testTag("media_composer_overlay")
    ) {
        PhotoPreviewScreen(
            items = items,
            recipientTitle = recipientTitle,
            mode = mode,
            caption = caption,
            onCaptionChanged = { caption = it },
            isSending = isSending,
            onRemoveAt = onRemoveAt,
            onAddMore = onAddMore,
            onCloseClick = requestDismiss,
            onSend = { enriched, cleanCaption ->
                focusManager.clearFocus(force = true)
                keyboard?.hide()
                onSend(enriched, cleanCaption)
            }
        )

        if (showDiscardConfirmation) {
            AlertDialog(
                onDismissRequest = { showDiscardConfirmation = false },
                title = { Text("Discard caption?") },
                text = { Text("Your caption will be lost if you close this preview.") },
                confirmButton = {
                    TextButton(onClick = {
                        showDiscardConfirmation = false
                        focusManager.clearFocus(force = true)
                        keyboard?.hide()
                        onDismiss()
                    }) { Text("Discard") }
                },
                dismissButton = {
                    TextButton(onClick = { showDiscardConfirmation = false }) { Text("Keep editing") }
                }
            )
        }
    }
}
