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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.example.data.FeedbackManager
import com.example.data.GifItem
import com.example.data.GifRepository
import com.example.data.MorganChatTheme
import com.example.ui.components.KineticStickerCard
import com.example.ui.components.KineticStickerCategory
import com.example.ui.components.KineticStickerPack
import com.example.ui.components.rememberMorganGifImageLoader
import com.example.ui.components.rememberShimmerModifier
import com.example.ui.theme.morganBounceClick

private val SHIMMER_ASPECT_RATIOS = listOf(1.35f, 0.85f, 1.05f, 1.50f, 0.90f, 1.25f)

/**
 * Dual-mode GIF & Morgan Stickers bottom sheet:
 * - **GIFs** tab (default): gap-free 2-column `LazyVerticalStaggeredGrid` masonry wall of real
 *   auto-playing animated GIFs from the configured GIPHY API using each GIF's natural aspect ratio.
 * - **Stickers** tab: preserves all curated Morgan kinetic reaction cards (`GG!`, `CLUTCH!`, `NO WAY`, etc.).
 * - **Device**: compact zero-permission picker (`image/gif`) uploading directly to Supabase bucket `chat`.
 * - Dynamically matches the active [MorganChatTheme] surface and accent color.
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
    onRetry: () -> Unit = {},
    chatTheme: MorganChatTheme = MorganChatTheme.MIDNIGHT_CARNIVAL
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val gifImageLoader = rememberMorganGifImageLoader()

    // Dynamic palette synchronized strictly with the active chat theme
    val isLight = chatTheme.isLight
    val sheetSurface = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> Color(0xFF0D1D27)
        MorganChatTheme.ESPRESSO_DARK -> Color(0xFF161210)
        MorganChatTheme.OAT_LIGHT -> Color(0xFFFAF6F0)
        MorganChatTheme.SAKURA_DUSK -> Color(0xFF1D1522)
        MorganChatTheme.MATCHA_PAPER -> Color(0xFFFAFBF8)
        MorganChatTheme.OCEAN_ABYSS -> Color(0xFF10212B)
        MorganChatTheme.AMBER_VINYL -> Color(0xFF201912)
        MorganChatTheme.NOTHING -> Color(0xFF050505)
        MorganChatTheme.NOTHING_LIGHT -> Color(0xFFF2F2EE)
    }
    val sheetElevated = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> Color.White.copy(alpha = 0.07f)
        MorganChatTheme.ESPRESSO_DARK -> Color.White.copy(alpha = 0.075f)
        MorganChatTheme.OAT_LIGHT -> Color.Black.copy(alpha = 0.06f)
        MorganChatTheme.SAKURA_DUSK -> Color.White.copy(alpha = 0.07f)
        MorganChatTheme.MATCHA_PAPER -> Color.Black.copy(alpha = 0.06f)
        MorganChatTheme.OCEAN_ABYSS -> Color.White.copy(alpha = 0.07f)
        MorganChatTheme.AMBER_VINYL -> Color.White.copy(alpha = 0.07f)
        MorganChatTheme.NOTHING -> Color(0xFF141414)
        MorganChatTheme.NOTHING_LIGHT -> Color(0xFFE6E6E0)
    }
    val sheetAccent = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> Color(0xFF34D399)
        MorganChatTheme.ESPRESSO_DARK -> Color(0xFFE85D2A)
        MorganChatTheme.OAT_LIGHT -> Color(0xFF4F7955)
        MorganChatTheme.SAKURA_DUSK -> Color(0xFFF49AC1)
        MorganChatTheme.MATCHA_PAPER -> Color(0xFF2E5A44)
        MorganChatTheme.OCEAN_ABYSS -> Color(0xFF4CC9F0)
        MorganChatTheme.AMBER_VINYL -> Color(0xFFE3A857)
        MorganChatTheme.NOTHING -> Color(0xFFD71921)
        MorganChatTheme.NOTHING_LIGHT -> Color(0xFFD71921)
    }
    val onSheetAccent = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> Color(0xFF062019)
        MorganChatTheme.ESPRESSO_DARK -> Color.White
        MorganChatTheme.OAT_LIGHT -> Color.White
        MorganChatTheme.SAKURA_DUSK -> Color(0xFF2B101C)
        MorganChatTheme.MATCHA_PAPER -> Color(0xFFFAFBF8)
        MorganChatTheme.OCEAN_ABYSS -> Color(0xFF041820)
        MorganChatTheme.AMBER_VINYL -> Color(0xFF211305)
        MorganChatTheme.NOTHING -> Color.White
        MorganChatTheme.NOTHING_LIGHT -> Color.White
    }
    val sheetTextPrimary = if (isLight) Color(0xFF1D1916) else Color(0xFFF3F7FA)
    val sheetTextMuted = if (isLight) Color(0xFF6B625A) else Color(0xFF93A7B8)
    val sheetHairline = if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.08f)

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
        containerColor = sheetSurface,
        contentColor = sheetTextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 14.dp)
                .padding(bottom = 14.dp)
                .testTag("gif_sticker_sheet")
        ) {
            // Compact Top Bar: Borderless recessed segmented pill (GIFs | Stickers, 36.dp) + tonal "Device" pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = sheetElevated,
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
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
                            accent = sheetAccent,
                            onAccent = onSheetAccent,
                            mutedColor = sheetTextMuted,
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
                            accent = sheetAccent,
                            onAccent = onSheetAccent,
                            mutedColor = sheetTextMuted,
                            testTag = "gif_segment_stickers",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                FeedbackManager.playUiTap()
                                activeSegment = 1
                            }
                        )
                    }
                }

                Surface(
                    onClick = {
                        FeedbackManager.playUiTap()
                        customGifLauncher.launch("image/gif")
                    },
                    shape = CircleShape,
                    color = sheetAccent.copy(alpha = 0.16f),
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("upload_custom_gif_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FileUpload,
                            contentDescription = "Pick GIF from Device",
                            tint = sheetAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Device",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = sheetAccent
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(7.dp))

            // Compact Borderless Tonal Search Bar (height = 40.dp)
            val activeQueryText = if (activeSegment == 0) state.query else stickerQuery
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = sheetElevated,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = sheetTextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (activeQueryText.isEmpty()) {
                            Text(
                                text = if (activeSegment == 0) {
                                    "Search animated GIFs (funny, gg, shocked…)"
                                } else {
                                    "Filter Morgan stickers (GG, 6 AGAIN, clutch…)"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                color = sheetTextMuted,
                                maxLines = 1
                            )
                        }
                        BasicTextField(
                            value = activeQueryText,
                            onValueChange = { next ->
                                if (activeSegment == 0) onQueryChanged(next) else stickerQuery = next
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.5.sp,
                                color = sheetTextPrimary
                            ),
                            cursorBrush = SolidColor(sheetAccent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gif_sticker_search_input")
                        )
                    }
                    if (activeQueryText.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                if (activeSegment == 0) onQueryChanged("") else stickerQuery = ""
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = sheetTextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(7.dp))

            if (activeSegment == 0) {
                // Slim Borderless Horizontal Category Chips (height = 30.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                            color = if (selected) sheetAccent else sheetElevated,
                            modifier = Modifier
                                .height(30.dp)
                                .testTag("gif_cat_${category.lowercase()}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Text(
                                    text = category,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (selected) onSheetAccent else sheetTextPrimary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                when {
                    state.isLoading && state.items.isEmpty() -> {
                        LazyVerticalStaggeredGrid(
                            columns = StaggeredGridCells.Fixed(2),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalItemSpacing = 8.dp,
                            contentPadding = PaddingValues(bottom = 8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 310.dp, max = 420.dp)
                        ) {
                            items(
                                count = SHIMMER_ASPECT_RATIOS.size,
                                key = { index -> "gif_shimmer_$index" },
                                contentType = { "gif_shimmer" }
                            ) { index ->
                                val shimmer = rememberShimmerModifier()
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(SHIMMER_ASPECT_RATIOS[index])
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(sheetElevated)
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
                                    color = sheetTextMuted,
                                    textAlign = TextAlign.Center
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (state.isGiphyConfigured) {
                                        Button(
                                            onClick = {
                                                FeedbackManager.playUiTap()
                                                onRetry()
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = sheetAccent,
                                                contentColor = onSheetAccent
                                            ),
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
                                        Text("Open Stickers", color = sheetAccent)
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
                                    color = sheetTextMuted
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                TextButton(onClick = onRetry) {
                                    Text("Try again", color = sheetAccent)
                                }
                            }
                        }
                    }

                    else -> {
                        val gifContext = LocalContext.current
                        val gifDensity = LocalDensity.current
                        val cellWidthPx = remember(gifDensity) { with(gifDensity) { 184.dp.roundToPx() } }
                        // Gap-free 2-Column Staggered Masonry Wall using each GIF's real aspectRatio (0.65f..1.8f)
                        LazyVerticalStaggeredGrid(
                            columns = StaggeredGridCells.Fixed(2),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalItemSpacing = 8.dp,
                            contentPadding = PaddingValues(bottom = 8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 310.dp, max = 420.dp)
                                .testTag("gif_remote_grid")
                        ) {
                            items(
                                items = state.items,
                                key = { it.id },
                                contentType = { "gif_item" }
                            ) { gif ->
                                val cardShape = RoundedCornerShape(14.dp)
                                val clampedRatio = gif.aspectRatio.coerceIn(0.65f, 1.8f)
                                val previewUrl = gif.previewUrl.ifBlank { gif.url }
                                val cellHeightPx = (cellWidthPx / clampedRatio).toInt().coerceIn(120, 420)
                                val gifRequest = remember(gifContext, previewUrl, cellWidthPx, cellHeightPx) {
                                    ImageRequest.Builder(gifContext)
                                        .data(previewUrl)
                                        .size(cellWidthPx, cellHeightPx)
                                        .precision(Precision.INEXACT)
                                        .crossfade(false)
                                        .build()
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(clampedRatio)
                                        .clip(cardShape)
                                        .background(sheetElevated)
                                        .morganBounceClick(pressedScale = 0.96f, haptic = true, playSound = false) {
                                            FeedbackManager.playUiTap()
                                            onSelectGif(gif)
                                        }
                                        .testTag("gif_grid_item_${gif.id}")
                                ) {
                                    AsyncImage(
                                        model = gifRequest,
                                        imageLoader = gifImageLoader,
                                        contentDescription = gif.title.ifBlank { "Animated GIF" },
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Stickers Tab: Existing Morgan Kinetic Reaction Cards (borderless tonal chips)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                            color = if (selected) sheetAccent else sheetElevated,
                            modifier = Modifier
                                .height(30.dp)
                                .testTag("gif_tab_${category.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(text = category.iconEmoji, fontSize = 12.sp)
                                Text(
                                    text = category.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (selected) onSheetAccent else sheetTextPrimary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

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
                                color = sheetTextMuted
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Switch to the GIFs tab to search millions of animated GIFs.",
                                style = MaterialTheme.typography.labelSmall,
                                color = sheetAccent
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
                            .heightIn(min = 280.dp, max = 390.dp)
                    ) {
                        items(
                            items = filteredStickers,
                            key = { it.id },
                            contentType = { "kinetic_sticker" }
                        ) { sticker ->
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
    onAccent: Color,
    mutedColor: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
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
                color = if (selected) onAccent else mutedColor,
                maxLines = 1
            )
        }
    }
}
