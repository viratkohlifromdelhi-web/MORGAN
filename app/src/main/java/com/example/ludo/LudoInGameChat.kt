package com.example.ludo

import android.content.Context
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GifBox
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.FeedbackManager
import com.example.data.MediaStorageService
import com.example.ui.GifPickerState
import com.example.ui.GifStickerSheet
import com.example.ui.components.KineticStickerCategory
import com.example.ui.components.KineticStickerMiniPill
import com.example.ui.components.KineticStickerPack
import com.example.ui.components.rememberMorganGifImageLoader
import com.example.ui.components.rememberShimmerBrush
import com.example.ui.theme.MorganThemeDefaults
import com.example.ui.theme.NoirGradientAmber
import com.example.ui.theme.NoirGradientPurple
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val LUDO_QUICK_REACTIONS = listOf(
    "6 pls 🙏",
    "Cut incoming 💀",
    "Lucky! 😭",
    "Clutch 🔥",
    "GG ⚡"
)

/**
 * Compact non-overlapping bottom bar for Portrait / Phone Ludo mode.
 * Designed to sit inside Scaffold(bottomBar = ...) so it claims its exact height
 * strictly below the bottom Player HUD row and NEVER overlaps dice or avatars.
 */
@Composable
fun LudoInGameChatBottomBar(
    chatMessagesFlow: StateFlow<List<LudoChatMessage>>,
    isChatExpandedFlow: StateFlow<Boolean>,
    unreadCountFlow: StateFlow<Int>,
    onToggleExpanded: () -> Unit,
    onSendQuickReaction: (String) -> Unit,
    onSendBoardReaction: (String) -> Unit = onSendQuickReaction,
    modifier: Modifier = Modifier
) {
    val chatMessages by chatMessagesFlow.collectAsStateWithLifecycle()
    val isExpanded by isChatExpandedFlow.collectAsStateWithLifecycle()
    val unreadCount by unreadCountFlow.collectAsStateWithLifecycle()
    val chatColors = MorganThemeDefaults.chatColors

    var showStickerStrip by rememberSaveable { mutableStateOf(false) }
    var showGifSheet by rememberSaveable { mutableStateOf(false) }

    val ludoBanterStickers = remember {
        KineticStickerPack.byCategory(KineticStickerCategory.LUDO_BANTER) +
            KineticStickerPack.byCategory(KineticStickerCategory.TRENDING).take(4)
    }

    val latestMsg = chatMessages.lastOrNull()

    val unreadPulseTransition = rememberInfiniteTransition(label = "ludo_chat_unread_glow")
    val unreadGlowAlpha by unreadPulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "unread_glow_alpha"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.Bottom
    ) {
        // Collapsible inline kinetic Ludo Banter sticker picker strip (pushes board up cleanly)
        AnimatedVisibility(
            visible = showStickerStrip,
            enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
            exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut()
        ) {
            Surface(
                color = if (chatColors.isNoirDark) Color(0xF0151520) else Color(0xF7FFFFFF),
                border = BorderStroke(1.dp, NoirGradientPurple.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .testTag("ludo_sticker_picker_strip")
            ) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(ludoBanterStickers, key = { it.id }) { sticker ->
                        KineticStickerMiniPill(
                            sticker = sticker,
                            modifier = Modifier
                                .clickable {
                                    FeedbackManager.playUiTap()
                                    onSendQuickReaction(sticker.stickerUrl)
                                    showStickerStrip = false
                                }
                                .testTag("ludo_sticker_${sticker.id}")
                        )
                    }
                }
            }
        }

        // Fixed-height Quick Reactions + 1-line In-Game Chat bar
        Surface(
            color = if (chatColors.isNoirDark) Color(0xF2101018) else Color(0xF8FFFFFF),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // One-tap quick reactions + sticker toggle strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            showGifSheet = true
                        },
                        shape = CircleShape,
                        color = if (showGifSheet) {
                            NoirGradientPurple.copy(alpha = 0.28f)
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            brush = Brush.horizontalGradient(listOf(NoirGradientPurple, NoirGradientAmber))
                        ),
                        modifier = Modifier.testTag("ludo_sticker_toggle_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GifBox,
                                contentDescription = stringResource(R.string.ludo_chat_stickers_desc),
                                tint = if (chatColors.isNoirDark) NoirGradientAmber else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "GIF",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    LUDO_QUICK_REACTIONS.forEach { reaction ->
                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                onSendBoardReaction(reaction)
                            },
                            shape = CircleShape,
                            color = if (chatColors.isNoirDark) {
                                Color(0xFF1D1D2B)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            border = BorderStroke(
                                1.dp,
                                if (chatColors.isNoirDark) {
                                    NoirGradientPurple.copy(alpha = 0.35f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier.testTag("ludo_quick_reaction_$reaction")
                        ) {
                            Text(
                                text = reaction,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // 1-line In-Game Chat toggle pill with unread badge
                val hasUnreadGlow = unreadCount > 0 && !isExpanded
                Surface(
                    onClick = onToggleExpanded,
                    shape = CircleShape,
                    color = if (hasUnreadGlow) {
                        MaterialTheme.colorScheme.primary.copy(alpha = if (chatColors.isNoirDark) 0.20f else 0.12f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    border = BorderStroke(
                        width = if (hasUnreadGlow) 1.5.dp else 1.dp,
                        color = if (hasUnreadGlow) {
                            MaterialTheme.colorScheme.primary.copy(alpha = unreadGlowAlpha)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ludo_chat_toggle_pill")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChatBubble,
                            contentDescription = stringResource(R.string.ludo_chat_title),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        if (latestMsg != null) {
                            val seatColor = LudoSeat.fromIndex(latestMsg.seat).color
                            val tickerSticker = remember(latestMsg.text) {
                                KineticStickerPack.resolveByUrl(latestMsg.text)
                            }
                            val tickerPreview = when {
                                tickerSticker != null -> "${tickerSticker.emoji} ${tickerSticker.headline}"
                                latestMsg.text.startsWith("http://") || latestMsg.text.startsWith("https://") -> "🎞️ Animated GIF"
                                else -> latestMsg.text
                            }
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(seatColor)
                            )
                            Text(
                                text = "${latestMsg.senderName}: $tickerPreview",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.ludo_chat_ticker_placeholder),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (hasUnreadGlow) {
                            Surface(
                                shape = CircleShape,
                                color = LudoSeat.RED.color
                            ) {
                                Text(
                                    text = if (unreadCount > 9) "9+" else unreadCount.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showGifSheet) {
        LudoGifPickerSheetHost(
            onDismiss = { showGifSheet = false },
            onSendGifOrSticker = { payload ->
                onSendQuickReaction(payload)
                showGifSheet = false
            }
        )
    }
}

/**
 * Full In-Game Chat Drawer rendered as a dismissible Material 3 ModalBottomSheet
 * so normal board play always remains unobstructed until the player taps the chat bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LudoInGameChatModalSheet(
    chatMessagesFlow: StateFlow<List<LudoChatMessage>>,
    isChatExpandedFlow: StateFlow<Boolean>,
    onDismiss: () -> Unit,
    onSendQuickReaction: (String) -> Unit,
    onSendTextMessage: (String) -> Unit
) {
    val isExpanded by isChatExpandedFlow.collectAsStateWithLifecycle()
    if (!isExpanded) return

    val chatMessages by chatMessagesFlow.collectAsStateWithLifecycle()
    val chatColors = MorganThemeDefaults.chatColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by rememberSaveable { mutableStateOf("") }
    var showGifSheet by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val ludoBanterStickers = remember {
        KineticStickerPack.byCategory(KineticStickerCategory.LUDO_BANTER)
    }
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)

    LaunchedEffect(imeBottom, chatMessages.size) {
        if (chatMessages.isNotEmpty()) {
            listState.animateScrollToItem(chatMessages.lastIndex)
        }
    }

    val sendDraft = {
        val clean = draft.trim().take(180)
        if (clean.isNotEmpty()) {
            onSendTextMessage(clean)
            draft = ""
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (chatColors.isNoirDark) Color(0xFF13131C) else Color(0xFFFFFFFF),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("ludo_chat_drawer")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 480.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 14.dp)
                .padding(bottom = 14.dp)
        ) {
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
                        imageVector = Icons.Rounded.ChatBubble,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.ludo_chat_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ludo_chat_collapse_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.ludo_chat_close_desc),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (chatMessages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.ludo_chat_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .heightIn(min = 100.dp, max = 280.dp)
                ) {
                    items(chatMessages, key = { it.id }) { msg ->
                        LudoChatRow(message = msg)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Quick banter stickers row inside the sheet
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(ludoBanterStickers, key = { it.id }) { sticker ->
                    KineticStickerMiniPill(
                        sticker = sticker,
                        modifier = Modifier.clickable {
                            onSendQuickReaction(sticker.stickerUrl)
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = { showGifSheet = true },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
                    border = BorderStroke(
                        1.dp,
                        Brush.horizontalGradient(listOf(NoirGradientPurple, NoirGradientAmber))
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ludo_chat_gif_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.GifBox,
                            contentDescription = "Open GIF and Stickers picker",
                            tint = if (chatColors.isNoirDark) NoirGradientAmber else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= 180) draft = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.ludo_chat_input_placeholder),
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(22.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { sendDraft() }),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ludo_chat_input")
                )
                Surface(
                    onClick = sendDraft,
                    enabled = draft.isNotBlank(),
                    shape = CircleShape,
                    color = if (draft.isNotBlank()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ludo_chat_send_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.chats_send_desc),
                            tint = if (draft.isNotBlank()) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

    if (showGifSheet) {
        LudoGifPickerSheetHost(
            onDismiss = { showGifSheet = false },
            onSendGifOrSticker = { payload ->
                onSendQuickReaction(payload)
                showGifSheet = false
            }
        )
    }
}

@Composable
private fun LudoChatRow(message: LudoChatMessage) {
    val seat = LudoSeat.fromIndex(message.seat)
    val sticker = remember(message.text) { KineticStickerPack.resolveByUrl(message.text) }
    val isRemoteGif = message.text.startsWith("http://") || message.text.startsWith("https://")
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = seat.color.copy(alpha = 0.18f),
            border = BorderStroke(1.dp, seat.color.copy(alpha = 0.85f))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(seat.color)
                )
                Text(
                    text = message.senderName.take(14),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = seat.color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        when {
            sticker != null -> {
                KineticStickerMiniPill(sticker = sticker)
            }
            isRemoteGif -> {
                val gifLoader = rememberMorganGifImageLoader()
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Black.copy(alpha = 0.08f),
                    modifier = Modifier
                        .widthIn(min = 120.dp, max = 200.dp)
                        .heightIn(min = 84.dp, max = 148.dp)
                        .testTag("ludo_gif_message_${message.id}")
                ) {
                    SubcomposeAsyncImage(
                        model = message.text,
                        imageLoader = gifLoader,
                        contentDescription = "Animated GIF",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth(),
                        loading = {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(100.dp)
                                    .background(rememberShimmerBrush())
                            )
                        }
                    )
                }
            }
            else -> {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/**
 * Permanently docked Live In-Game Chat + Quick Reactions + Banter Stickers side panel
 * for Expanded Landscape tablets (e.g., Redmi Pad 2 Pro 12.1-inch).
 */
@Composable
fun LudoDockedChatPanel(
    chatMessagesFlow: StateFlow<List<LudoChatMessage>>,
    onSendQuickReaction: (String) -> Unit,
    onSendTextMessage: (String) -> Unit,
    onSendBoardReaction: (String) -> Unit = onSendQuickReaction,
    modifier: Modifier = Modifier
) {
    val chatMessages by chatMessagesFlow.collectAsStateWithLifecycle()
    val chatColors = MorganThemeDefaults.chatColors
    var draft by rememberSaveable { mutableStateOf("") }
    var showStickerStrip by rememberSaveable { mutableStateOf(false) }
    var showGifSheet by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val ludoBanterStickers = remember {
        KineticStickerPack.byCategory(KineticStickerCategory.LUDO_BANTER) +
            KineticStickerPack.byCategory(KineticStickerCategory.TRENDING).take(4)
    }
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)

    LaunchedEffect(imeBottom, chatMessages.size) {
        if (chatMessages.isNotEmpty()) {
            listState.animateScrollToItem(chatMessages.lastIndex)
        }
    }

    val sendDraft = {
        val clean = draft.trim().take(180)
        if (clean.isNotEmpty()) {
            onSendTextMessage(clean)
            draft = ""
        }
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (chatColors.isNoirDark) Color(0xFF13131A) else Color(0xFFFDFCFB),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("ludo_docked_chat_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChatBubble,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.ludo_chat_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Scrollable live room chat feed
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (chatMessages.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.ludo_chat_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(chatMessages, key = { it.id }) { msg ->
                            LudoChatRow(message = msg)
                        }
                    }
                }
            }

            // Optional inline sticker picker strip inside docked panel
            AnimatedVisibility(visible = showStickerStrip) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(ludoBanterStickers, key = { it.id }) { sticker ->
                        KineticStickerMiniPill(
                            sticker = sticker,
                            modifier = Modifier.clickable {
                                onSendQuickReaction(sticker.stickerUrl)
                                showStickerStrip = false
                            }
                        )
                    }
                }
            }

            // One-tap quick reactions + stickers toggle row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = { showGifSheet = true },
                    shape = CircleShape,
                    color = if (showGifSheet) {
                        NoirGradientPurple.copy(alpha = 0.25f)
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                    },
                    border = BorderStroke(
                        1.dp,
                        Brush.horizontalGradient(listOf(NoirGradientPurple, NoirGradientAmber))
                    ),
                    modifier = Modifier.testTag("ludo_docked_sticker_toggle")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GifBox,
                            contentDescription = stringResource(R.string.ludo_chat_stickers_desc),
                            tint = if (chatColors.isNoirDark) NoirGradientAmber else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "GIF",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                LUDO_QUICK_REACTIONS.forEach { reaction ->
                    Surface(
                        onClick = { onSendBoardReaction(reaction) },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.testTag("ludo_docked_reaction_$reaction")
                    ) {
                        Text(
                            text = reaction,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            // Always-ready message composer
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= 180) draft = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.ludo_chat_input_placeholder),
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(22.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { sendDraft() }),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ludo_docked_chat_input")
                )
                Surface(
                    onClick = sendDraft,
                    enabled = draft.isNotBlank(),
                    shape = CircleShape,
                    color = if (draft.isNotBlank()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ludo_docked_chat_send")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.chats_send_desc),
                            tint = if (draft.isNotBlank()) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

    if (showGifSheet) {
        LudoGifPickerSheetHost(
            onDismiss = { showGifSheet = false },
            onSendGifOrSticker = { payload ->
                onSendQuickReaction(payload)
                showGifSheet = false
            }
        )
    }
}

/**
 * Shared Ludo In-Game GIF & Animated Reaction Cards bottom sheet host.
 * Supports all 40 built-in animated reaction cards PLUS "Pick GIF from Device"
 * uploaded directly to Supabase Storage bucket `chat` (`image/gif`).
 */
@Composable
private fun LudoGifPickerSheetHost(
    onDismiss: () -> Unit,
    onSendGifOrSticker: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val storageService = remember { MediaStorageService() }
    var query by rememberSaveable { mutableStateOf("") }
    var isUploading by remember { mutableStateOf(false) }

    val state = remember(query, isUploading) {
        GifPickerState(
            isOpen = true,
            query = query,
            isLoading = isUploading,
            isGiphyConfigured = false,
            items = storageService.searchGifs(query)
        )
    }

    GifStickerSheet(
        state = state,
        onDismiss = {
            if (!isUploading) onDismiss()
        },
        onQueryChanged = { query = it },
        onSelectGif = { gif ->
            onSendGifOrSticker(gif.url)
        },
        onUploadCustomGifUri = { uri ->
            if (isUploading) return@GifStickerSheet
            scope.launch {
                isUploading = true
                val uploadedUrl = uploadLudoGifToSupabase(context, storageService, uri)
                isUploading = false
                if (uploadedUrl != null) {
                    onSendGifOrSticker(uploadedUrl)
                }
            }
        }
    )
}

private suspend fun uploadLudoGifToSupabase(
    context: Context,
    storageService: MediaStorageService,
    uri: Uri
): String? = withContext(Dispatchers.IO) {
    val bytes = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val raw = stream.readBytes()
            if (raw.isEmpty() || raw.size > 8 * 1024 * 1024) null else raw
        }
    }.getOrNull() ?: return@withContext null

    storageService.uploadMedia(
        chatId = "ludo_chat",
        fileName = "ludo_${System.currentTimeMillis()}.gif",
        contentType = "image/gif",
        bytes = bytes,
        preferHeavyStorage = false
    ).getOrNull()?.publicUrl
}
