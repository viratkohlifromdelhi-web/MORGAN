package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.request.ImageRequest
import com.example.data.ChatSchemaConstants
import com.example.data.MediaProcessor
import com.example.ui.PendingMediaDraft
import com.example.ui.theme.MorganTheme
import kotlinx.coroutines.launch

@Composable
fun MediaComposerOverlay(
    items: List<PendingMediaDraft>,
    recipientTitle: String,
    initialCaption: String = "",
    onRemoveAt: (Int) -> Unit,
    onAddMore: () -> Unit,
    onDismiss: () -> Unit,
    onSend: (List<PendingMediaDraft>, String) -> Unit
) {
    if (items.isEmpty()) return
    val colors = MorganTheme.colors
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val reduced = com.example.ui.theme.LocalReducedMotion.current
    val addMedia = {
        keyboard?.hide()
        com.example.data.FeedbackManager.playUiTap()
        onAddMore()
    }
    val scope = rememberCoroutineScope()
    var caption by remember { mutableStateOf(initialCaption) }
    var showDiscardConfirmation by remember { mutableStateOf(false) }
    var resolvedDurations by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var previousUris by remember { mutableStateOf(items.map { it.uri }) }

    val pagerState = rememberPagerState(
        initialPage = 0,
        pageCount = { items.size.coerceAtLeast(1) }
    )

    // Focus newly added media and keep the page valid after removals.
    LaunchedEffect(items.map { it.uri }) {
        if (items.isNotEmpty()) {
            val currentUris = items.map { it.uri }
            val appended = currentUris.size > previousUris.size && currentUris.take(previousUris.size) == previousUris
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

    val requestDismiss = {
        keyboard?.hide()
        if (caption.isNotBlank() && caption != initialCaption) showDiscardConfirmation = true else onDismiss()
    }

    // Resolve exact video durations in background for crisp pills
    LaunchedEffect(items) {
        val missing = items.filter { it.isVideo && it.durationMs <= 0L && it.uri.toString() !in resolvedDurations }
        missing.forEach { draft ->
            val dur = MediaProcessor.extractVideoDurationMs(context, draft.uri)
            if (dur > 0L) {
                resolvedDurations = resolvedDurations + (draft.uri.toString() to dur)
            }
        }
    }

    Dialog(
        onDismissRequest = {
            requestDismiss()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0C1019))
                .testTag("media_composer_overlay")
        ) {
            // 1. Center full-bleed HorizontalPager preview
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val draft = items.getOrNull(page) ?: return@HorizontalPager
                val durationMs = draft.durationMs.takeIf { it > 0L }
                    ?: resolvedDurations[draft.uri.toString()] ?: 0L
                val imageLoader = rememberMorganGifImageLoader()
                val imageRequest = remember(draft.uri, draft.isVideo) {
                    ImageRequest.Builder(context)
                        .data(draft.uri)
                        .size(coil.size.Size.ORIGINAL)
                        .scale(coil.size.Scale.FIT)
                        .apply {
                            if (draft.isVideo) decoderFactory(VideoFrameDecoder.Factory())
                        }
                        .crossfade(false)
                        .build()
                }
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = imageRequest,
                        imageLoader = imageLoader,
                        contentDescription = if (draft.isVideo) "Video preview" else "Photo preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                top = 76.dp,
                                bottom = if (items.size > 1) 172.dp else 108.dp
                            )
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
                                .padding(start = 18.dp, bottom = if (items.size > 1) 186.dp else 118.dp)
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

            // 2. Top dark gradient bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.76f), Color.Transparent)
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = {
                        requestDismiss()
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .testTag("media_composer_close")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Discard media",
                        tint = Color.White
                    )
                }

                Column(modifier = Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (recipientTitle.isNotBlank()) {
                        Text(
                            text = recipientTitle,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = if (items.size > 1) {
                            "${(pagerState.currentPage + 1).coerceAtMost(items.size)} of ${items.size}"
                        } else if (items.first().isVideo) {
                            "Video Preview"
                        } else {
                            "Photo Preview"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.75f)
                    )
                }

                if (items.size < 10) {
                    IconButton(
                        onClick = addMedia,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .testTag("media_composer_add_more")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add more media",
                            tint = Color.White
                        )
                    }
                } else {
                    Spacer(Modifier.size(44.dp))
                }
            }

            // 3. Bottom controls: thumbnail strip + caption pill + terracotta Send FAB
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.82f),
                                Color(0xFF0C1019)
                            )
                        )
                    )
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(top = 14.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (items.size > 1) {
                    val thumbs = androidx.compose.foundation.lazy.rememberLazyListState()
                    LaunchedEffect(pagerState.settledPage, items.size) {
                        val target = pagerState.settledPage.coerceIn(items.indices)
                        val layout = thumbs.layoutInfo
                        val visible = layout.visibleItemsInfo.any {
                            it.index == target && it.offset >= 0 && it.offset + it.size <= layout.viewportEndOffset
                        }
                        if (!visible) {
                            if (reduced) thumbs.scrollToItem(target) else thumbs.animateScrollToItem(target)
                        }
                    }
                    LazyRow(
                        state = thumbs,
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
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
                                    .size(58.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) colors.primary else Color.White.copy(alpha = 0.24f),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .semantics { selected = isSelected }
                                    .clickable {
                                        com.example.data.FeedbackManager.playUiTap()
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
                                            .size(14.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(2.dp)
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.72f))
                                        .clickable { com.example.data.FeedbackManager.playUiTap(); onRemoveAt(idx) },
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
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.White.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                                    modifier = Modifier.size(58.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = "Add more photos or videos",
                                            tint = Color.White,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = Color(0xFF212939),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 13.dp)
                        ) {
                            if (caption.isEmpty()) {
                                Text(
                                    text = "Add a caption…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.54f)
                                )
                            }
                            BasicTextField(
                                value = caption,
                                onValueChange = { if (it.length <= 1000) caption = it },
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
                            keyboard?.hide()
                            val enriched = items.map { draft ->
                                val dur = draft.durationMs.takeIf { it > 0L }
                                    ?: resolvedDurations[draft.uri.toString()] ?: 0L
                                if (dur != draft.durationMs) draft.copy(durationMs = dur) else draft
                            }
                            onSend(enriched, caption.trim())
                        },
                        shape = RoundedCornerShape(26.dp),
                        color = colors.primary,
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("media_composer_send_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (items.size > 1) "Send (${items.size})" else "Send",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                ),
                                color = colors.onPrimary
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send media",
                                tint = colors.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (showDiscardConfirmation) {
                AlertDialog(
                    onDismissRequest = { showDiscardConfirmation = false },
                    title = { Text("Discard caption?") },
                    text = { Text("Your caption will be lost if you close this composer.") },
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
}
