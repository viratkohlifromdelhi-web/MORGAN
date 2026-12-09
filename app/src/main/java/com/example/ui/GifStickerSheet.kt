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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.data.GifItem
import com.example.ui.components.KineticStickerCard
import com.example.ui.components.KineticStickerCategory
import com.example.ui.components.KineticStickerPack
import com.example.ui.components.rememberMorganGifImageLoader
import com.example.ui.components.rememberShimmerBrush
import com.example.ui.theme.MorganThemeDefaults

/**
 * Zero-key instant GIF & Animated Kinetic Sticker bottom sheet.
 * - Works out-of-the-box with 40 curated animated stickers across 4 instant tabs:
 *   Trending Reactions, Ludo Banter, Hype & Love, Funny / Savage.
 * - Includes zero-permission Custom `.gif` upload button (SAF OpenDocument `image/gif`).
 * - Shows a 5th live GIPHY search tab ONLY when a real `GIPHY_API_KEY` is configured.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GifStickerSheet(
    state: GifPickerState,
    onDismiss: () -> Unit,
    onQueryChanged: (String) -> Unit,
    onSelectGif: (GifItem) -> Unit,
    onUploadCustomGifUri: (Uri) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val chatColors = MorganThemeDefaults.chatColors
    val gifImageLoader = rememberMorganGifImageLoader()

    // Tab indices: 0..3 = KineticStickerCategory, 4 = Optional GIPHY Search (only if configured)
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val showGiphyTab = state.isGiphyConfigured
    val isGiphyTabActive = showGiphyTab && selectedTabIndex == 4

    // Zero-permission SAF document picker filtered to animated GIFs only
    val customGifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onUploadCustomGifUri(uri)
        }
    }

    val activeCategory = KineticStickerCategory.entries.getOrNull(selectedTabIndex)
        ?: KineticStickerCategory.TRENDING

    val filteredStickers = remember(state.query, activeCategory, selectedTabIndex) {
        if (state.query.isNotBlank()) {
            // Search across all categories when user types a keyword
            KineticStickerPack.search(state.query, category = null)
        } else {
            KineticStickerPack.byCategory(activeCategory)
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
            // Header row + Custom .GIF Upload pill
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
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = chatColors.displayAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "GIFs & Stickers",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    onClick = { customGifLauncher.launch(arrayOf("image/gif")) },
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
                            contentDescription = "Upload custom GIF",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Upload .GIF",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Instant search filter bar
            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChanged,
                placeholder = {
                    Text(
                        text = if (isGiphyTabActive) "Search GIPHY GIFs…" else "Filter stickers (GG, Ludo, clutch, hype…)",
                        style = MaterialTheme.typography.bodySmall
                    )
                },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(19.dp))
                },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChanged("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear filter", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gif_sticker_search_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Scrollable Category Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                KineticStickerCategory.entries.forEachIndexed { idx, category ->
                    val selected = selectedTabIndex == idx
                    Surface(
                        onClick = { selectedTabIndex = idx },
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

                if (showGiphyTab) {
                    val selected = selectedTabIndex == 4
                    Surface(
                        onClick = { selectedTabIndex = 4 },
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
                        modifier = Modifier.testTag("gif_tab_giphy")
                    ) {
                        Text(
                            text = "GIF Search",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Grid Body
            if (isGiphyTabActive) {
                val remoteItems = state.items.filter {
                    it.url.startsWith("http://") || it.url.startsWith("https://")
                }
                when {
                    state.isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                    remoteItems.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No GIFs matched \"${state.query}\" — try a sticker tab or Upload .GIF!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 240.dp, max = 380.dp)
                        ) {
                            items(remoteItems, key = { it.id }) { gif ->
                                Surface(
                                    onClick = { onSelectGif(gif) },
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(124.dp)
                                        .testTag("giphy_tile_${gif.id}")
                                ) {
                                    SubcomposeAsyncImage(
                                        model = gif.url,
                                        imageLoader = gifImageLoader,
                                        contentDescription = gif.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxWidth(),
                                        loading = {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(124.dp)
                                                    .background(rememberShimmerBrush())
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                if (filteredStickers.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "No stickers matched \"${state.query}\"",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Tap Upload .GIF above to send any animated GIF from your device.",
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
                            .heightIn(min = 260.dp, max = 390.dp)
                    ) {
                        items(filteredStickers, key = { it.id }) { sticker ->
                            KineticStickerCard(
                                sticker = sticker,
                                compact = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onSelectGif(sticker.toGifItem()) }
                                    .testTag("kinetic_sticker_${sticker.id}")
                            )
                        }
                    }
                }
            }
        }
    }
}
