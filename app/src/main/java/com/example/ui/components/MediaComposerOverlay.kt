package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.request.ImageRequest
import coil.size.Scale
import coil.size.Size
import com.example.data.ChatSchemaConstants
import com.example.data.FeedbackManager
import com.example.data.MediaProcessor
import com.example.ui.PendingMediaDraft
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorganTheme
import kotlinx.coroutines.launch

private val PreviewCanvasDark = Color(0xFF0B0B0C)
private val PreviewDockSurface = Color(0xFF0B0B0C).copy(alpha = 0.92f)
private val PreviewPillSurface = Color.White.copy(alpha = 0.10f)
private val PreviewPillBorder = Color.White.copy(alpha = 0.14f)

@Composable
fun MediaComposerOverlay(
    items: List<PendingMediaDraft>,
    recipientTitle: String,
    initialCaption: String = "",
    isSending: Boolean = false,
    onRemoveAt: (Int) -> Unit,
    onAddMore: () -> Unit,
    onDismiss: () -> Unit,
    onSend: (List<PendingMediaDraft>, String) -> Unit
) {
    if (items.isEmpty()) return
    val colors = MorganTheme.colors
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val reduced = LocalReducedMotion.current
    val scope = rememberCoroutineScope()

    var caption by remember { mutableStateOf(initialCaption) }
    var showDiscardConfirmation by remember { mutableStateOf(false) }
    var resolvedDurations by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var previousUris by remember { mutableStateOf(items.map { it.uri }) }
    var isCurrentPageZoomed by remember { mutableStateOf(false) }

    val pagerState = rememberPagerState(
        initialPage = 0,
        pageCount = { items.size.coerceAtLeast(1) }
    )

    val addMedia = {
        if (!isSending) {
            keyboard?.hide()
            FeedbackManager.playUiTap()
            onAddMore()
        }
    }

    // Focus newly appended media and keep page valid after removals.
    LaunchedEffect(items.map { it.uri }) {
        if (items.isNotEmpty()) {
            val currentUris = items.map { it.uri }
            val appended = currentUris.size > previousUris.size &&
                currentUris.take(previousUris.size) == previousUris
            val targetPage = when {
                appended -> items.lastIndex
                pagerState.currentPage >= items.size -> items.lastIndex
                else -> pagerState.currentPage
            }
            if (targetPage != pagerState.currentPage) {
                if (reduced) pagerState.scrollToPage(targetPage)
                else pagerState.animateScrollToPage(targetPage)
            }
            previousUris = currentUris
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        isCurrentPageZoomed = false
    }

    val requestDismiss = {
        if (!isSending) {
            keyboard?.hide()
            if (caption.isNotBlank() && caption != initialCaption) {
                showDiscardConfirmation = true
            } else {
                onDismiss()
            }
        }
    }

    LaunchedEffect(items) {
        val missing = items.filter {
            it.isVideo && it.durationMs <= 0L && it.uri.toString() !in resolvedDurations
        }
        missing.forEach { draft ->
            val dur = MediaProcessor.extractVideoDurationMs(context, draft.uri)
            if (dur > 0L) {
                resolvedDurations = resolvedDurations + (draft.uri.toString() to dur)
            }
        }
    }

    Dialog(
        onDismissRequest = requestDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        // Strict 3-part vertical Column: Top Bar -> Weighted Stage -> Pinned Bottom Send Dock
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(PreviewCanvasDark)
                .testTag("media_composer_overlay")
        ) {
            // 1. Top Bar (Close | Recipient + Counter | + Add More)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PreviewCanvasDark)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    onClick = requestDismiss,
                    enabled = !isSending,
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, PreviewPillBorder),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .testTag("media_composer_close")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Discard media",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (recipientTitle.isNotBlank()) {
                        Text(
                            text = recipientTitle,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val subtitle = when {
                        items.size > 1 -> "${(pagerState.currentPage + 1).coerceIn(1, items.size)} of ${items.size}"
                        items.first().isVideo -> "Video Preview"
                        else -> "Photo Preview"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1
                    )
                }

                if (items.size < 10) {
                    Surface(
                        onClick = addMedia,
                        enabled = !isSending,
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, PreviewPillBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .testTag("media_composer_add_more")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add more photos",
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.size(48.dp))
                }
            }

            // 2. Center Stage (weight(1f), clipToBounds, pinch-to-zoom HorizontalPager)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds(),
                contentAlignment = Alignment.Center
            ) {
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = !isCurrentPageZoomed,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val draft = items.getOrNull(page) ?: return@HorizontalPager
                    val durationMs = draft.durationMs.takeIf { it > 0L }
                        ?: resolvedDurations[draft.uri.toString()] ?: 0L
                    PreviewStagePage(
                        draft = draft,
                        durationMs = durationMs,
                        onZoomStateChange = { zoomed ->
                            if (pagerState.currentPage == page) {
                                isCurrentPageZoomed = zoomed
                            }
                        }
                    )
                }
            }

            // 3. Pinned Bottom Send Dock (Thumb strip when N > 1 + Caption pill + 48dp circular Send FAB)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PreviewDockSurface)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (items.size > 1) {
                    val thumbsState = rememberLazyListState()
                    LaunchedEffect(pagerState.settledPage, items.size) {
                        val target = pagerState.settledPage.coerceIn(items.indices)
                        val layout = thumbsState.layoutInfo
                        val visible = layout.visibleItemsInfo.any {
                            it.index == target && it.offset >= 0 && it.offset + it.size <= layout.viewportEndOffset
                        }
                        if (!visible) {
                            if (reduced) thumbsState.scrollToItem(target)
                            else thumbsState.animateScrollToItem(target)
                        }
                    }

                    LazyRow(
                        state = thumbsState,
                        contentPadding = PaddingValues(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        itemsIndexed(
                            items = items,
                            key = { idx, item -> "${idx}_${item.uri}" }
                        ) { idx, draft ->
                            val isSelected = idx == pagerState.currentPage
                            val thumbReq = remember(draft.uri, draft.isVideo) {
                                ImageRequest.Builder(context)
                                    .data(draft.uri)
                                    .apply {
                                        if (draft.isVideo) decoderFactory(VideoFrameDecoder.Factory())
                                    }
                                    .size(160)
                                    .build()
                            }
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) colors.primary else Color.White.copy(alpha = 0.22f),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .semantics { selected = isSelected }
                                    .clickable(enabled = !isSending) {
                                        FeedbackManager.playUiTap()
                                        scope.launch {
                                            if (reduced) pagerState.scrollToPage(idx)
                                            else pagerState.animateScrollToPage(idx)
                                        }
                                    }
                            ) {
                                AsyncImage(
                                    model = thumbReq,
                                    contentDescription = "${if (draft.isVideo) "Video" else "Photo"} ${idx + 1}${if (isSelected) ", selected" else ""}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (draft.isVideo) {
                                    Icon(
                                        imageVector = Icons.Rounded.Videocam,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(4.dp)
                                            .size(13.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(2.dp)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.78f))
                                        .clickable(enabled = !isSending) {
                                            FeedbackManager.playUiTap()
                                            onRemoveAt(idx)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove item ${idx + 1}",
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }

                        if (items.size < 10) {
                            item(key = "add_more_tile") {
                                Surface(
                                    onClick = addMedia,
                                    enabled = !isSending,
                                    shape = RoundedCornerShape(10.dp),
                                    color = PreviewPillSurface,
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                    modifier = Modifier.size(52.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = "Add more photos",
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Caption Pill + 48dp Circular Send Button Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = PreviewPillSurface,
                        border = BorderStroke(1.dp, PreviewPillBorder),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 46.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (caption.isEmpty()) {
                                Text(
                                    text = "Add a caption...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.56f),
                                    maxLines = 1
                                )
                            }
                            BasicTextField(
                                value = caption,
                                onValueChange = { if (!isSending && it.length <= 1000) caption = it },
                                enabled = !isSending,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                                cursorBrush = SolidColor(colors.primary),
                                maxLines = 4,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("media_composer_caption_input")
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            if (!isSending) {
                                keyboard?.hide()
                                val enriched = items.map { draft ->
                                    val dur = draft.durationMs.takeIf { it > 0L }
                                        ?: resolvedDurations[draft.uri.toString()] ?: 0L
                                    if (dur != draft.durationMs) draft.copy(durationMs = dur) else draft
                                }
                                onSend(enriched, caption.trim())
                            }
                        },
                        enabled = !isSending,
                        shape = CircleShape,
                        color = if (isSending) colors.primary.copy(alpha = 0.72f) else colors.primary,
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("media_composer_send_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isSending) {
                                CircularProgressIndicator(
                                    color = colors.onPrimary,
                                    strokeWidth = 2.4.dp,
                                    modifier = Modifier.size(22.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Send media",
                                    tint = colors.onPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showDiscardConfirmation) {
            AlertDialog(
                onDismissRequest = { showDiscardConfirmation = false },
                title = { Text("Discard caption?") },
                text = { Text("Your caption will be lost if you close this preview.") },
                confirmButton = {
                    TextButton(onClick = {
                        showDiscardConfirmation = false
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

@Composable
private fun PreviewStagePage(
    draft: PendingMediaDraft,
    durationMs: Long,
    onZoomStateChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val imageLoader = rememberMorganGifImageLoader()
    val imageRequest = remember(draft.uri, draft.isVideo) {
        ImageRequest.Builder(context)
            .data(draft.uri)
            .size(Size.ORIGINAL)
            .scale(Scale.FIT)
            .apply {
                if (draft.isVideo) decoderFactory(VideoFrameDecoder.Factory())
            }
            .crossfade(false)
            .build()
    }

    var scale by remember(draft.uri) { mutableFloatStateOf(1f) }
    var offset by remember(draft.uri) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(scale) {
        onZoomStateChange(scale > 1.02f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (!draft.isVideo) {
                    Modifier
                        .pointerInput(draft.uri) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.05f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.4f
                                    }
                                }
                            )
                        }
                        .pointerInput(draft.uri) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val event = awaitPointerEvent()
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    val isMultiTouch = event.changes.size >= 2
                                    if (isMultiTouch || scale > 1.02f) {
                                        val newScale = (scale * zoomChange).coerceIn(1f, 4f)
                                        scale = newScale
                                        if (newScale > 1.02f) {
                                            val maxX = (size.width * (newScale - 1f)) / 2f
                                            val maxY = (size.height * (newScale - 1f)) / 2f
                                            offset = Offset(
                                                x = (offset.x + panChange.x).coerceIn(-maxX, maxX),
                                                y = (offset.y + panChange.y).coerceIn(-maxY, maxY)
                                            )
                                        } else {
                                            offset = Offset.Zero
                                        }
                                        event.changes.forEach { it.consume() }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        }
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = imageRequest,
            imageLoader = imageLoader,
            contentDescription = if (draft.isVideo) "Video preview" else "Photo preview",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
        )

        if (draft.isVideo) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.56f))
                    .border(1.5.dp, Color.White.copy(alpha = 0.72f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Video ready to send",
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.Black.copy(alpha = 0.65f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (durationMs > 0L) {
                            ChatSchemaConstants.formatDuration(((durationMs + 500L) / 1000L).toInt())
                        } else {
                            "Video"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White
                    )
                }
            }
        }
    }
}
