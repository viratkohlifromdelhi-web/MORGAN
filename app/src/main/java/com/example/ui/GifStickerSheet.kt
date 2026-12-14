package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Gif
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.data.FeedbackManager
import com.example.data.GifItem
import com.example.data.GifRepository
import com.example.ui.components.KineticStickerCard
import com.example.ui.components.KineticStickerCategory
import com.example.ui.components.KineticStickerPack
import com.example.ui.components.rememberMorganGifImageLoader
import com.example.ui.components.rememberShimmerModifier
import com.example.ui.theme.MorganThemeDefaults

/**
 * Dual-mode GIF & Morgan Stickers bottom sheet:
 * - **GIFs** tab (default): real auto-playing animated GIFs from the configured GIPHY API
 *   (`Trending`, `Reactions`, `Funny`, `Gaming`, `Love` quick chips + 350ms debounced live search).
 * - **Stickers** tab: preserves all curated Morgan kinetic reaction cards (`GG!`, `CLUTCH!`, `NO WAY`, etc.).
 * - **Pick GIF from Device**: zero-permission picker (`image/gif`) uploading directly to Supabase bucket `chat`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GifStickerSheet(
    state: GifPickerState,
    onDismiss: () -> Unit,
    onQueryChanged: (String) -> Unit,
    onSelectGif: (GifItem) -> Unit,
    onUploadCustomGifUri: (Uri) -> Unit,
    onSelectCategory: (String) -> Unit = {},
    onRetry: () -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val chatColors = MorganThemeDefaults.chatColors
    val gifImageLoader = rememberMorganGifImageLoader()

    // 0 = Real GIFs (default), 1 = Morgan Stickers
    var activeSegment by rememberSaveable { mutableIntStateOf(0) }
    var stickerTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var stickerQuery by rememberSaveable { mutableStateOf("") }

    // Zero-permission content picker filtered to animated GIFs only
    val customGifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            onUploadCustomGifUri(uri)
        }
    }

    val activeStickerCategory = KineticStickerCategory.entries.getOrNull(stickerTabIndex)
        ?: KineticStickerCategory.TRENDING

    val filteredStickers = remember(stickerQuery, activeStickerCategory) {
        if (stickerQuery.isNotBlank()) {
            KineticStickerPack.search(stickerQuery, category = null)
        } else {
            KineticStickerPack.byCategory(activeStickerCategory)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
                .testTag("gif_sticker_sheet")
        ) {
            // Header row + "Pick GIF from Device" button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (activeSegment == 0) Icons.Rounded.Gif else Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = chatColors.displayAccent,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = if (activeSegment == 0) "GIFs" else "Morgan Stickers",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    onClick = {
                        FeedbackManager.playUiTap()
                        customGifLauncher.launch("image/gif")
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("upload_custom_gif_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FileUpload,
                            contentDescription = "Pick GIF from Device",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Pick GIF from Device",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Sleek top segmented toggle: GIFs (default) | Stickers
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .testTag("gif_picker_segment_toggle")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GifSegmentButton(
                        label = "GIFs",
                        selected = activeSegment == 0,
                        accent = chatColors.displayAccent,
                        testTag = "gif_segment_gifs",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            FeedbackManager.playUiTap()
                            activeSegment = 0
                        }
                    )
                    GifSegmentButton(
                        label = "Stickers",
                        selected = activeSegment == 1,
                        accent = chatColors.displayAccent,
                        testTag = "gif_segment_stickers",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            FeedbackManager.playUiTap()
                            activeSegment = 1
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Search bar (live API search on GIFs tab, local filter on Stickers tab)
            val activeQueryText = if (activeSegment == 0) state.query else stickerQuery
            OutlinedTextField(
                value = activeQueryText,
                onValueChange = { next ->
                    if (activeSegment == 0) onQueryChanged(next) else stickerQuery = next
                },
                placeholder = {
                    Text(
                        text = if (activeSegment == 0) {
                            "Search animated GIFs (funny, gg, shocked…)"
                        } else {
                            "Filter Morgan stickers (GG, 6 AGAIN, clutch…)"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(19.dp))
                },
                trailingIcon = {
                    if (activeQueryText.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                if (activeSegment == 0) onQueryChanged("") else stickerQuery = ""
                            }
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gif_sticker_search_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            if (activeSegment == 0) {
                // Category Quick Chips querying the GIPHY API
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GifRepository.QUICK_CATEGORIES.forEach { category ->
                        val selected = state.query.isBlank() &&
                            state.selectedCategory.equals(category, ignoreCase = true)
                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                onSelectCategory(category)
                            },
                            shape = CircleShape,
                            color = if (selected) {
                                chatColors.displayAccent
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            border = BorderStroke(
                                1.dp,
                                if (selected) Color.Transparent else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.testTag("gif_cat_${category.lowercase()}")
                        ) {
                            Text(
                                text = category,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                when {
                    state.isLoading && state.items.isEmpty() -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 280.dp, max = 380.dp)
                        ) {
                            items(6) {
                                val shimmer = rememberShimmerModifier()
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1.25f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .then(shimmer)
                                )
                            }
                        }
                    }

                    state.errorMessage != null && state.items.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(horizontal = 20.dp)
                            ) {
                                Text(
                                    text = state.errorMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (state.isGiphyConfigured) {
                                        Button(
                                            onClick = {
                                                FeedbackManager.playUiTap()
                                                onRetry()
                                            },
                                            modifier = Modifier.testTag("gif_retry_button")
                                        ) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.size(6.dp))
                                            Text("Retry")
                                        }
                                    }
                                    TextButton(
                                        onClick = {
                                            FeedbackManager.playUiTap()
                                            activeSegment = 1
                                        }
                                    ) {
                                        Text("Open Stickers")
                                    }
                                }
                            }
                        }
                    }

                    state.items.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (state.query.isNotBlank()) {
                                        "No GIFs found for \"${state.query}\""
                                    } else {
                                        "No trending GIFs available right now"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                TextButton(onClick = onRetry) {
                                    Text("Try again")
                                }
                            }
                        }
                    }

                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 280.dp, max = 380.dp)
                                .testTag("gif_remote_grid")
                        ) {
                            items(state.items, key = { it.id }) { gif ->
                                val cardShape = RoundedCornerShape(14.dp)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(gif.aspectRatio.coerceIn(0.85f, 1.55f))
                                        .clip(cardShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .clickable {
                                            FeedbackManager.playUiTap()
                                            onSelectGif(gif)
                                        }
                                        .testTag("gif_grid_item_${gif.id}")
                                ) {
                                    SubcomposeAsyncImage(
                                        model = gif.previewUrl.ifBlank { gif.url },
                                        imageLoader = gifImageLoader,
                                        contentDescription = gif.title.ifBlank { "Animated GIF" },
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                        loading = {
                                            val shimmer = rememberShimmerModifier()
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .then(shimmer)
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Stickers Tab: Existing Morgan Kinetic Reaction Cards
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    KineticStickerCategory.entries.forEachIndexed { idx, category ->
                        val selected = stickerTabIndex == idx
                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                stickerTabIndex = idx
                            },
                            shape = CircleShape,
                            color = if (selected) {
                                chatColors.displayAccent
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            border = BorderStroke(
                                1.dp,
                                if (selected) Color.Transparent else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.testTag("gif_tab_${category.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(text = category.iconEmoji)
                                Text(
                                    text = category.label,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (filteredStickers.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "No stickers matched \"$stickerQuery\"",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Switch to the GIFs tab to search millions of animated GIFs.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                        contentPadding = PaddingValues(bottom = 8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 260.dp, max = 360.dp)
                    ) {
                        items(filteredStickers, key = { it.id }) { sticker ->
                            KineticStickerCard(
                                sticker = sticker,
                                compact = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        FeedbackManager.playUiTap()
                                        onSelectGif(sticker.toGifItem())
                                    }
                                    .testTag("kinetic_sticker_${sticker.id}")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GifSegmentButton(
    label: String,
    selected: Boolean,
    accent: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(11.dp),
        color = if (selected) accent else Color.Transparent,
        modifier = modifier
            .fillMaxSize()
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                ),
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
