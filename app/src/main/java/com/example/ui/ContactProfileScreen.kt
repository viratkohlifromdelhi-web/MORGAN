package com.example.ui

import com.example.ui.theme.morganArrival
import com.example.ui.theme.morganEngraving
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.HeadsetMic
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ChatMessage
import com.example.data.ChatRoom
import com.example.data.ChatSchemaConstants
import com.example.data.ConnectionStatus
import com.example.data.FeedbackManager
import com.example.data.MediaItem
import com.example.data.MorganChatTheme
import com.example.data.ThemeMode
import com.example.data.UserPresenceInfo
import com.example.data.UserProfile
import com.example.data.feedback.FeedbackEventKind
import com.example.ludo.LudoRivalryRecord
import com.example.ludo.LudoStatsRepository
import com.example.ui.components.FullScreenMediaViewer
import com.example.ui.components.MorganCachedImage
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.components.MorganSquircleShape
import com.example.ui.components.MorganTonalCard
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.SlidingFilterPillBar
import com.example.ui.theme.SlidingFilterPillItem
import com.example.ui.theme.chatThemePreviewColors
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.profileAccentForTheme
import com.example.ui.theme.withTabularDigits
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val JOINED_MONTH_YEAR_FMT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)

private val LAST_SEEN_DATE_FMT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())

private val REPORT_REASONS = listOf(
    "Spam",
    "Harassment",
    "Inappropriate Content",
    "Fake Account"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ContactProfileScreen(
    contact: UserProfile,
    currentUserId: String,
    presence: UserPresenceInfo,
    chat: ChatRoom?,
    chatTheme: MorganChatTheme,
    isChatMuted: Boolean,
    isBlockedByMe: Boolean,
    isBlockedByThem: Boolean,
    onBack: () -> Unit,
    onStartVoiceCall: () -> Unit,
    onChallengeGame: (gameHubIndex: Int) -> Unit,
    onSearchInChat: () -> Unit,
    onToggleMute: () -> Unit,
    onSelectChatTheme: (MorganChatTheme) -> Unit,
    onJumpToPinned: () -> Unit,
    onDeleteChat: () -> Unit,
    onBlockUser: () -> Unit,
    onUnblockUser: () -> Unit,
    onReportUser: (reason: String, note: String) -> Unit,
    onLoadSharedMedia: suspend () -> List<ChatMessage>,
    onShowSnackbar: (String) -> Unit,
    isFollowing: Boolean = false,
    isFollowedByThem: Boolean = false,
    isFollowBusy: Boolean = false,
    connectionStatus: ConnectionStatus = ConnectionStatus.UNLOCKED,
    isConnectionBusy: Boolean = false,
    onToggleFollow: () -> Unit = {},
    onSendChatRequest: () -> Unit = {},
    onCancelChatRequest: () -> Unit = {},
    onAcceptChatRequest: () -> Unit = {},
    onDeclineChatRequest: () -> Unit = {},
    onOpenMessage: () -> Unit = {},
    onOpenFollowersSheet: (initialTab: Int) -> Unit = {},
    isCurrentUserAdmin: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val density = LocalDensity.current

    val isBlockedEitherWay = isBlockedByMe || isBlockedByThem
    val effectiveConnectionStatus = if (isCurrentUserAdmin) {
        ConnectionStatus.UNLOCKED
    } else {
        connectionStatus
    }
    val displayName = contact.displayName.ifBlank {
        contact.username.ifBlank { "Morgan User" }
    }
    val peerThemeMode = remember(contact.theme) { ThemeMode.fromStored(contact.theme) }
    val peerSig = remember(peerThemeMode) { profileAccentForTheme(peerThemeMode) }
    val rawHandle = contact.username.trim().removePrefix("@")
    val handleLabel = if (rawHandle.isNotBlank()) "@$rawHandle" else ""
    val avatarUrl = if (isBlockedByThem) {
        ""
    } else {
        contact.photoURL.trim().ifBlank {
            chat?.participantInfo?.get(contact.uid)?.photoURL?.trim().orEmpty()
        }
    }

    var isOverflowOpen by remember { mutableStateOf(false) }
    var showGamePicker by remember { mutableStateOf(false) }
    var showThemePicker by remember { mutableStateOf(false) }
    var showBlockConfirm by remember { mutableStateOf(false) }
    var showReportSheet by remember { mutableStateOf(false) }
    var showAllMediaModal by remember { mutableStateOf(false) }
    var showMatchHistoryModal by remember { mutableStateOf(false) }
    var avatarViewerOpen by remember { mutableStateOf(false) }
    var selectedProfileTab by remember(contact.uid) { mutableIntStateOf(0) }

    var mediaMessages by remember(chat?.id) { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var isLoadingMedia by remember(chat?.id) { mutableStateOf(chat != null) }
    var viewerStartIndex by remember { mutableIntStateOf(-1) }

    val pairId = remember(currentUserId, contact.uid) {
        LudoStatsRepository.buildPairId(currentUserId, contact.uid)
    }
    var rivalryRecord by remember(pairId) {
        mutableStateOf(com.example.data.AppPreloader.cachedRivalries.value[pairId])
    }

    val isOverlayActive = LocalWarmOverlayActive.current

    LaunchedEffect(isOverlayActive, currentUserId, contact.uid) {
        if (isOverlayActive && contact.uid.isNotBlank() && contact.uid != currentUserId) {
            rivalryRecord = LudoStatsRepository.fetchRivalry(currentUserId, contact.uid)
        }
    }

    val isMediaTabOpen = selectedProfileTab == 1
    LaunchedEffect(isOverlayActive, chat?.id, isMediaTabOpen) {
        if (isOverlayActive && chat != null) {
            if (mediaMessages.isEmpty()) {
                isLoadingMedia = true
            }
            val loaded = runCatching { onLoadSharedMedia() }.getOrNull()
            if (loaded != null) {
                mediaMessages = loaded
            }
            isLoadingMedia = false
        }
    }

    val flatSharedMedia = remember(mediaMessages) {
        mediaMessages.flatMap { msg ->
            msg.resolvedMediaItems().map { item ->
                Triple(item, msg.senderName.ifBlank { displayName }, ChatSchemaConstants.formatMessageTime(msg.createdAt))
            }
        }
    }

    BackHandler(enabled = isOverlayActive, onBack = onBack)

    val joinedLabel = remember(contact.createdAt) {
        val ts = contact.createdAt
        if (ts != null) {
            val zdt = Instant.ofEpochSecond(ts.seconds).atZone(ZoneId.systemDefault())
            "Joined ${JOINED_MONTH_YEAR_FMT.format(zdt)}"
        } else {
            ""
        }
    }

    val statusSubtitle = remember(presence, isBlockedByMe, isBlockedByThem) {
        when {
            isBlockedByMe -> "Blocked"
            isBlockedByThem -> ""
            presence.isOnline -> "Online now"
            presence.lastChangedMs > 0L -> formatProfileLastSeen(presence.lastChangedMs)
            else -> ""
        }
    }

    val ludoStats = contact.effectiveLudoStats
    val chessStats = contact.effectiveChessStats
    val winRatePercent = if (ludoStats.gamesPlayed > 0) {
        ((ludoStats.gamesWon * 100f) / ludoStats.gamesPlayed).roundToInt()
    } else {
        0
    }

    val destructiveRed = Color(0xFFFF646E)
    val emeraldOnline = Color(0xFF39D29A)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .testTag("contact_profile_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // 1. Minimal Editorial Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        FeedbackManager.playUiClose()
                        onBack()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("contact_profile_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                Box {
                    IconButton(
                        onClick = {
                            FeedbackManager.playUiTap()
                            isOverflowOpen = true
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("contact_profile_overflow_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "More options",
                            tint = colors.textSecondary
                        )
                    }

                    if (isOverflowOpen) {
                        val xOff = with(density) { (-8).dp.toPx().roundToInt() }
                        val yOff = with(density) { 46.dp.toPx().roundToInt() }
                        Popup(
                            alignment = Alignment.TopEnd,
                            offset = IntOffset(xOff, yOff),
                            onDismissRequest = { isOverflowOpen = false },
                            properties = PopupProperties(focusable = true)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = colors.surfaceElevated,
                                shadowElevation = 16.dp,
                                border = BorderStroke(1.dp, colors.hairline),
                                modifier = Modifier.width(214.dp)
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    if (handleLabel.isNotBlank()) {
                                        ContactMiniMenuRow(
                                            icon = Icons.Outlined.ContentCopy,
                                            label = "Copy $handleLabel",
                                            tint = colors.textPrimary,
                                            onClick = {
                                                isOverflowOpen = false
                                                FeedbackManager.playUiTap()
                                                clipboard.setText(AnnotatedString(handleLabel))
                                                Toast.makeText(context, "Copied $handleLabel", Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                        HorizontalDivider(color = colors.hairline, thickness = 0.5.dp)
                                    }
                                    ContactMiniMenuRow(
                                        icon = Icons.Outlined.Share,
                                        label = "Share Contact",
                                        tint = colors.textPrimary,
                                        onClick = {
                                            isOverflowOpen = false
                                            FeedbackManager.playUiTap()
                                            val shareText = buildString {
                                                append("Connect with $displayName")
                                                if (handleLabel.isNotBlank()) append(" ($handleLabel)")
                                                append(" on Morgan")
                                            }
                                            val intent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, shareText)
                                            }
                                            runCatching {
                                                context.startActivity(Intent.createChooser(intent, "Share Contact"))
                                            }
                                        }
                                    )
                                    HorizontalDivider(color = colors.hairline, thickness = 0.5.dp)
                                    ContactMiniMenuRow(
                                        icon = Icons.Outlined.Flag,
                                        label = "Report User",
                                        tint = destructiveRed,
                                        onClick = {
                                            isOverflowOpen = false
                                            FeedbackManager.playUiTap()
                                            showReportSheet = true
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Scrollable Editorial Content Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // 1. INSTAGRAM-STYLE SOCIAL PROFILE HEADER
                    MorganTonalCard(
                        containerColor = colors.surface,
                        cornerRadius = 22.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                peerSig.accentColor.copy(
                                                    alpha = if (colors.isDark) 0.16f else 0.11f
                                                ),
                                                Color.Transparent
                                            )
                                        )
                                    )
                            )
                            peerSig.headerDrawableRes?.let { headerRes ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(178.dp)
                                ) {
                                    Image(
                                        painter = painterResource(headerRes),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        alpha = 0.16f,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(
                                                        Color.Transparent,
                                                        colors.surface.copy(alpha = 0.58f),
                                                        colors.surface
                                                    )
                                                )
                                            )
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .morganEngraving(colors, compact = true).padding(18.dp).morganArrival(),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                            // Top Row: 78.dp Squircle Avatar + 3-column tabular stats (Followers | Following | Matches)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                val rimGradient = Brush.linearGradient(
                                    colors = listOf(peerSig.accentColor, peerSig.secondaryColor)
                                )
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(84.dp)
                                        .clip(MorganSquircleShape)
                                        .border(1.75.dp, rimGradient, MorganSquircleShape)
                                        .padding(3.dp)
                                        .clickable(enabled = avatarUrl.isNotBlank()) {
                                            FeedbackManager.playUiTap()
                                            avatarViewerOpen = true
                                        }
                                        .testTag("contact_profile_avatar")
                                ) {
                                    MorganSquircleAvatar(
                                        name = displayName,
                                        photoUrl = avatarUrl,
                                        size = 76.dp,
                                        seed = contact.uid.ifBlank { displayName },
                                        isOnline = !isBlockedEitherWay && presence.isOnline
                                    )
                                }

                                Row(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    InstagramProfileStatColumn(
                                        count = contact.followersCount,
                                        label = "Followers",
                                        onClick = {
                                            FeedbackManager.playUiTap()
                                            onOpenFollowersSheet(0)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("contact_profile_followers_stat")
                                    )
                                    InstagramProfileStatColumn(
                                        count = contact.followingCount,
                                        label = "Following",
                                        onClick = {
                                            FeedbackManager.playUiTap()
                                            onOpenFollowersSheet(1)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("contact_profile_following_stat")
                                    )
                                    InstagramProfileStatColumn(
                                        count = contact.totalMatchesPlayed,
                                        label = "Matches",
                                        onClick = null,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("contact_profile_matches_stat")
                                    )
                                }
                            }

                            // Name, @username, online status, bio, joined date
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = displayName,
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontFamily = DisplayFontFamily,
                                            fontSize = 21.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f, fill = false)
                                            .testTag("contact_profile_display_name")
                                    )
                                    if (isFollowedByThem && !isBlockedEitherWay) {
                                        Surface(
                                            shape = CircleShape,
                                            color = colors.surfaceElevated
                                        ) {
                                            Text(
                                                text = "Follows you",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 10.5.sp
                                                ),
                                                color = colors.textSecondary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (handleLabel.isNotBlank()) {
                                        Surface(
                                            onClick = {
                                                FeedbackManager.playUiTap()
                                                clipboard.setText(AnnotatedString(handleLabel))
                                                Toast.makeText(context, "Copied $handleLabel", Toast.LENGTH_SHORT).show()
                                            },
                                            shape = CircleShape,
                                            color = colors.surfaceElevated,
                                            border = BorderStroke(0.75.dp, colors.hairline),
                                            modifier = Modifier.testTag("contact_profile_username_pill")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                            ) {
                                                Text(
                                                    text = handleLabel,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontWeight = FontWeight.SemiBold
                                                    ),
                                                    color = colors.textSecondary
                                                )
                                                Icon(
                                                    imageVector = Icons.Outlined.ContentCopy,
                                                    contentDescription = "Copy username",
                                                    tint = colors.textSecondary.copy(alpha = 0.72f),
                                                    modifier = Modifier.size(11.dp)
                                                )
                                            }
                                        }
                                    }

                                    Surface(
                                        shape = CircleShape,
                                        color = peerSig.accentColor.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, peerSig.accentColor.copy(alpha = 0.40f)),
                                        modifier = Modifier.testTag("contact_profile_theme_badge")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(peerSig.accentColor)
                                            )
                                            Text(
                                                text = peerSig.label,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = colors.textPrimary,
                                                maxLines = 1
                                            )
                                        }
                                    }

                                    if (statusSubtitle.isNotBlank()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            if (!isBlockedEitherWay && presence.isOnline) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(7.dp)
                                                        .clip(CircleShape)
                                                        .background(emeraldOnline)
                                                )
                                            }
                                            Text(
                                                text = statusSubtitle,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = if (!isBlockedEitherWay && presence.isOnline) FontWeight.SemiBold else FontWeight.Normal
                                                ),
                                                color = when {
                                                    isBlockedByMe -> destructiveRed
                                                    presence.isOnline -> emeraldOnline
                                                    else -> colors.textSecondary
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                val resolvedBio = contact.bio.trim().ifBlank { contact.statusMessage.trim() }
                                if (resolvedBio.isNotBlank() && !isBlockedByThem) {
                                    Text(
                                        text = resolvedBio,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textPrimary.copy(alpha = 0.9f),
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                }

                                if (joinedLabel.isNotBlank()) {
                                    Text(
                                        text = joinedLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary.copy(alpha = 0.72f)
                                    )
                                }
                            }

                            // Full-width Split Social Action Row: [ Follow / Following / Follow Back ] | [ Message / Send Request / Requested / Accept ]
                            if (!isBlockedEitherWay) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isFollowing) {
                                        OutlinedButton(
                                            onClick = {
                                                FeedbackManager.playUiTap()
                                                onToggleFollow()
                                            },
                                            enabled = !isFollowBusy,
                                            shape = RoundedCornerShape(14.dp),
                                            border = BorderStroke(1.dp, colors.hairline),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 42.dp)
                                                .testTag("contact_profile_follow_button")
                                        ) {
                                            if (isFollowBusy) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp,
                                                    color = colors.textPrimary
                                                )
                                            } else {
                                                Text(
                                                    text = "Following",
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                    color = colors.textPrimary
                                                )
                                            }
                                        }
                                    } else {
                                        Button(
                                            onClick = {
                                                FeedbackManager.playUiTap()
                                                onToggleFollow()
                                            },
                                            enabled = !isFollowBusy,
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = colors.primary,
                                                contentColor = colors.onPrimary
                                            ),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 42.dp)
                                                .testTag("contact_profile_follow_button")
                                        ) {
                                            if (isFollowBusy) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp,
                                                    color = colors.onPrimary
                                                )
                                            } else {
                                                Text(
                                                    text = if (isFollowedByThem) "Follow Back" else "Follow",
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                                )
                                            }
                                        }
                                    }

                                    when (effectiveConnectionStatus) {
                                        ConnectionStatus.UNLOCKED -> {
                                            OutlinedButton(
                                                onClick = {
                                                    FeedbackManager.playUiTap()
                                                    onOpenMessage()
                                                },
                                                enabled = !isConnectionBusy,
                                                shape = RoundedCornerShape(14.dp),
                                                border = BorderStroke(1.dp, colors.hairline),
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .defaultMinSize(minHeight = 42.dp)
                                                    .testTag("contact_profile_message_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.Chat,
                                                    contentDescription = null,
                                                    tint = colors.textPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "Message",
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                    color = colors.textPrimary
                                                )
                                            }
                                        }

                                        ConnectionStatus.NONE -> {
                                            OutlinedButton(
                                                onClick = {
                                                    FeedbackManager.playUiTap()
                                                    onSendChatRequest()
                                                },
                                                enabled = !isConnectionBusy,
                                                shape = RoundedCornerShape(14.dp),
                                                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.55f)),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .defaultMinSize(minHeight = 42.dp)
                                                    .testTag("contact_profile_send_request_button")
                                            ) {
                                                if (isConnectionBusy) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(16.dp),
                                                        strokeWidth = 2.dp,
                                                        color = colors.primary
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Rounded.PersonAdd,
                                                        contentDescription = null,
                                                        tint = colors.primary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(5.dp))
                                                    Text(
                                                        text = "Request",
                                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                        color = colors.primary
                                                    )
                                                }
                                            }
                                        }

                                        ConnectionStatus.OUTGOING_PENDING -> {
                                            OutlinedButton(
                                                onClick = {
                                                    FeedbackManager.playUiTap()
                                                    onCancelChatRequest()
                                                },
                                                enabled = !isConnectionBusy,
                                                shape = RoundedCornerShape(14.dp),
                                                border = BorderStroke(1.dp, colors.hairline),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .defaultMinSize(minHeight = 42.dp)
                                                    .testTag("contact_profile_requested_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Schedule,
                                                    contentDescription = null,
                                                    tint = colors.textSecondary,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                    text = "Requested",
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                    color = colors.textSecondary
                                                )
                                            }
                                        }

                                        ConnectionStatus.INCOMING_PENDING -> {
                                            Button(
                                                onClick = {
                                                    FeedbackManager.playUiTap()
                                                    onAcceptChatRequest()
                                                },
                                                enabled = !isConnectionBusy,
                                                shape = RoundedCornerShape(14.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = colors.secondary,
                                                    contentColor = colors.onPrimary
                                                ),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .defaultMinSize(minHeight = 42.dp)
                                                    .testTag("contact_profile_accept_request_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                    text = "Accept",
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }

                    // 2. 4-TILE QUICK-ACTION GLASS ROW (Voice, Play, Search, Mute)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("contact_profile_quick_actions"),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ProfileQuickActionTile(
                            icon = Icons.Outlined.HeadsetMic,
                            label = "Voice",
                            enabled = !isBlockedEitherWay && effectiveConnectionStatus == ConnectionStatus.UNLOCKED,
                            accent = colors.secondary,
                            onClick = {
                                if (isBlockedEitherWay) {
                                    onShowSnackbar("Action unavailable")
                                } else if (effectiveConnectionStatus != ConnectionStatus.UNLOCKED) {
                                    onShowSnackbar("Accept or unlock chat to start a voice call.")
                                } else {
                                    FeedbackManager.playUiTap()
                                    onStartVoiceCall()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("contact_profile_action_voice")
                        )
                        ProfileQuickActionTile(
                            icon = Icons.Outlined.SportsEsports,
                            label = "Play",
                            enabled = !isBlockedEitherWay,
                            accent = colors.accentGold,
                            onClick = {
                                if (isBlockedEitherWay) {
                                    onShowSnackbar("Action unavailable")
                                } else {
                                    FeedbackManager.playUiTap()
                                    showGamePicker = true
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("contact_profile_action_play")
                        )
                        ProfileQuickActionTile(
                            icon = Icons.Rounded.Search,
                            label = "Search",
                            enabled = chat != null,
                            accent = colors.primary,
                            onClick = {
                                FeedbackManager.playUiTap()
                                onSearchInChat()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("contact_profile_action_search")
                        )
                        ProfileQuickActionTile(
                            icon = if (isChatMuted) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                            label = if (isChatMuted) "Muted" else "Mute",
                            isActive = isChatMuted,
                            enabled = chat != null,
                            accent = colors.primary,
                            onClick = {
                                FeedbackManager.playUiTap()
                                onToggleMute()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("contact_profile_action_mute")
                        )
                    }

                    // 2.5 SEGMENTED PROFILE TABS (Games & Rivalry | Shared Media | Controls)
                    val profileTabItems = remember(flatSharedMedia.size) {
                        listOf(
                            SlidingFilterPillItem(
                                key = "contact_tab_games",
                                label = "Games & Rivalry",
                                testTag = "contact_tab_games"
                            ),
                            SlidingFilterPillItem(
                                key = "contact_tab_media",
                                label = if (flatSharedMedia.isNotEmpty()) "Media (${flatSharedMedia.size})" else "Shared Media",
                                testTag = "contact_tab_media"
                            ),
                            SlidingFilterPillItem(
                                key = "contact_tab_controls",
                                label = "Controls",
                                testTag = "contact_tab_controls"
                            )
                        )
                    }
                    SlidingFilterPillBar(
                        items = profileTabItems,
                        selectedIndex = selectedProfileTab,
                        onSelect = { idx -> selectedProfileTab = idx },
                        contentPadding = PaddingValues(horizontal = 0.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // 3. GAMING IDENTITY & HEAD-TO-HEAD RIVALRY CARD (Tab 0)
                    if (selectedProfileTab == 0) {
                    MorganTonalCard(
                        containerColor = colors.surface,
                        cornerRadius = 22.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("contact_profile_rivalry_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "HEAD-TO-HEAD RIVALRY",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp
                                    ),
                                    color = colors.textSecondary
                                )
                                Surface(
                                    onClick = {
                                        if (isBlockedEitherWay) {
                                            onShowSnackbar("Action unavailable")
                                        } else {
                                            FeedbackManager.playUiTap()
                                            onChallengeGame(0)
                                        }
                                    },
                                    shape = CircleShape,
                                    color = colors.primaryContainer,
                                    modifier = Modifier.testTag("contact_profile_rematch_button")
                                ) {
                                    Text(
                                        text = if ((rivalryRecord?.totalMatches ?: 0) > 0) "Rematch →" else "Challenge →",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = colors.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            val myWins = rivalryRecord?.winsByUid?.get(currentUserId) ?: 0
                            val theirWins = rivalryRecord?.winsByUid?.get(contact.uid) ?: 0
                            val totalRivalryMatches = rivalryRecord?.totalMatches ?: 0
                            val myShare = when {
                                myWins + theirWins <= 0 -> 0.5f
                                else -> (myWins.toFloat() / (myWins + theirWins).toFloat()).coerceIn(0.12f, 0.88f)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Column {
                                    Text(
                                        text = "You",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                    Text(
                                        text = myWins.toString(),
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            fontFamily = DisplayFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ).withTabularDigits(),
                                        color = colors.primary
                                    )
                                }
                                Text(
                                    text = if (totalRivalryMatches > 0) {
                                        "$totalRivalryMatches ${if (totalRivalryMatches == 1) "match" else "matches"}"
                                    } else {
                                        "No clashes yet"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = displayName.substringBefore(" "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = theirWins.toString(),
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            fontFamily = DisplayFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ).withTabularDigits(),
                                        color = colors.accentGold
                                    )
                                }
                            }

                            // Split Rivalry Bar (Terracotta vs Gold)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceElevated),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(myShare)
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                        .background(colors.primary)
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f - myShare)
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                        .background(colors.accentGold)
                                )
                            }

                            HorizontalDivider(color = colors.hairline, thickness = 0.5.dp)

                            // Friend's Ludo Stats Chips
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ContactStatChip(
                                    value = ludoStats.gamesWon.toString(),
                                    label = "Ludo Wins",
                                    accent = colors.accentGold,
                                    modifier = Modifier.weight(1f)
                                )
                                ContactStatChip(
                                    value = "$winRatePercent%",
                                    label = "Win Rate",
                                    accent = colors.secondary,
                                    modifier = Modifier.weight(1f)
                                )
                                ContactStatChip(
                                    value = ludoStats.bestWinStreak.toString(),
                                    label = "Best Streak",
                                    accent = colors.primary,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            HorizontalDivider(color = colors.hairline, thickness = 0.5.dp)

                            // Friend's Chess Identity & Head-to-Head Rivalry
                            val myChessWins = rivalryRecord?.chessWinsByUid?.get(currentUserId) ?: 0
                            val theirChessWins = rivalryRecord?.chessWinsByUid?.get(contact.uid) ?: 0
                            val chessDraws = rivalryRecord?.chessDraws ?: 0
                            val totalChessH2H = rivalryRecord?.chessTotalMatches ?: 0
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "♟️ CHESS IDENTITY",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp
                                    ),
                                    color = colors.textSecondary
                                )
                                Surface(
                                    onClick = {
                                        if (isBlockedEitherWay) {
                                            onShowSnackbar("Action unavailable")
                                        } else {
                                            FeedbackManager.playUiTap()
                                            onChallengeGame(2)
                                        }
                                    },
                                    shape = CircleShape,
                                    color = colors.secondaryContainer,
                                    modifier = Modifier.testTag("contact_profile_chess_challenge_button")
                                ) {
                                    Text(
                                        text = "Play Chess →",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = colors.secondary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ContactStatChip(
                                    value = "${chessStats.eloRating}",
                                    label = "Chess ELO",
                                    accent = colors.accentGold,
                                    modifier = Modifier.weight(1f)
                                )
                                ContactStatChip(
                                    value = if (chessStats.gamesPlayed > 0) "${chessStats.avgAccuracyPercent}%" else "—",
                                    label = "Accuracy",
                                    accent = colors.secondary,
                                    modifier = Modifier.weight(1f)
                                )
                                ContactStatChip(
                                    value = if (totalChessH2H > 0) {
                                        if (chessDraws > 0) "$myChessWins–$theirChessWins ($chessDraws)" else "$myChessWins–$theirChessWins"
                                    } else {
                                        "0–0"
                                    },
                                    label = "Chess H2H",
                                    accent = colors.primary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    showMatchHistoryModal = true
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = colors.primary.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.42f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("contact_view_game_history_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = "View Game History & Key Analysis",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = colors.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    }

                    // 4. SHARED MEDIA & FILES PREVIEW CARD (Tab 1)
                    if (selectedProfileTab == 1) {
                    if (chat != null) {
                        MorganTonalCard(
                            containerColor = colors.surface,
                            cornerRadius = 22.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("contact_profile_shared_media_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "SHARED MEDIA",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.8.sp
                                            ),
                                            color = colors.textSecondary
                                        )
                                        if (flatSharedMedia.isNotEmpty()) {
                                            Surface(
                                                shape = CircleShape,
                                                color = colors.surfaceElevated
                                            ) {
                                                Text(
                                                    text = flatSharedMedia.size.toString(),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                                                        .withTabularDigits(),
                                                    color = colors.textPrimary,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (flatSharedMedia.isNotEmpty()) {
                                        Text(
                                            text = "See All →",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = colors.primary,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    FeedbackManager.playUiTap()
                                                    showAllMediaModal = true
                                                }
                                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                                .testTag("contact_profile_see_all_media")
                                        )
                                    }
                                }

                                if (isLoadingMedia) {
                                    Text(
                                        text = "Loading shared photos & videos…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                } else if (flatSharedMedia.isEmpty()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PhotoLibrary,
                                            contentDescription = null,
                                            tint = colors.textSecondary.copy(alpha = 0.65f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Photos and videos you exchange will appear here.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                } else {
                                    val gridRows = remember(flatSharedMedia) { flatSharedMedia.chunked(3) }
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        gridRows.forEachIndexed { rowIdx, rowItems ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                rowItems.forEachIndexed { colIdx, (item, _, _) ->
                                                    val idx = rowIdx * 3 + colIdx
                                                    val thumbUrl = item.thumbnailUrl.ifBlank { item.url }
                                                    val decodeVideoFrame = item.isVideo && item.thumbnailUrl.isBlank()
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .aspectRatio(1f)
                                                            .clip(RoundedCornerShape(11.dp))
                                                            .background(colors.surfaceElevated)
                                                            .morganBounceClick(
                                                                pressedScale = 0.968f,
                                                                haptic = false,
                                                                playSound = true
                                                            ) {
                                                                viewerStartIndex = idx
                                                            }
                                                            .testTag("contact_shared_media_thumb_$idx")
                                                    ) {
                                                        MorganCachedImage(
                                                            url = thumbUrl,
                                                            fallbackUrl = if (item.thumbnailUrl.isNotBlank() && !item.isVideo) item.url else "",
                                                            targetSizeDp = 120.dp,
                                                            contentDescription = if (item.isVideo) "Shared video" else "Shared photo",
                                                            contentScale = ContentScale.Crop,
                                                            enableVideoFrameDecoder = decodeVideoFrame,
                                                            fallback = {
                                                                Icon(
                                                                    imageVector = if (item.isVideo) Icons.Rounded.PlayArrow else Icons.Rounded.BrokenImage,
                                                                    contentDescription = null,
                                                                    tint = colors.textSecondary.copy(alpha = 0.45f),
                                                                    modifier = Modifier.size(22.dp)
                                                                )
                                                            },
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                        if (item.isVideo) {
                                                            Box(
                                                                contentAlignment = Alignment.Center,
                                                                modifier = Modifier
                                                                    .align(Alignment.Center)
                                                                    .size(26.dp)
                                                                    .clip(CircleShape)
                                                                    .background(Color.Black.copy(alpha = 0.56f))
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Rounded.PlayArrow,
                                                                    contentDescription = null,
                                                                    tint = Color.White,
                                                                    modifier = Modifier.size(16.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                repeat(3 - rowItems.size) {
                                                    Spacer(modifier = Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        MorganTonalCard(
                            containerColor = colors.surface,
                            cornerRadius = 22.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(18.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PhotoLibrary,
                                    contentDescription = null,
                                    tint = colors.textSecondary.copy(alpha = 0.65f),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Start a conversation to share photos and videos together.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                    }

                    // 5. CHAT CONTROLS & PRIVACY CARDS (Tab 2)
                    if (selectedProfileTab == 2) {
                    if (chat != null) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "CHAT CONTROLS",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp
                                ),
                                color = colors.textSecondary,
                                modifier = Modifier.padding(start = 6.dp)
                            )
                            MorganTonalCard(
                                containerColor = colors.surface,
                                cornerRadius = 22.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                ContactControlRow(
                                    icon = Icons.Outlined.Palette,
                                    iconTint = colors.primary,
                                    title = "Chat Theme",
                                    subtitle = chatTheme.displayLabel,
                                    onClick = {
                                        FeedbackManager.playUiTap()
                                        showThemePicker = true
                                    },
                                    modifier = Modifier.testTag("contact_profile_chat_theme")
                                )
                                HorizontalDivider(
                                    color = colors.hairline,
                                    thickness = 0.5.dp,
                                    modifier = Modifier.padding(start = 58.dp, end = 16.dp)
                                )
                                val pinnedSnippet = chat.pinnedMessageText?.takeIf { it.isNotBlank() }
                                ContactControlRow(
                                    icon = Icons.Outlined.PushPin,
                                    iconTint = colors.accentGold,
                                    title = "Pinned Messages",
                                    subtitle = pinnedSnippet ?: "No pinned message yet",
                                    onClick = {
                                        FeedbackManager.playUiTap()
                                        if (pinnedSnippet != null) {
                                            onJumpToPinned()
                                        } else {
                                            onShowSnackbar("Long-press any message in chat to pin it.")
                                        }
                                    },
                                    modifier = Modifier.testTag("contact_profile_pinned")
                                )
                                HorizontalDivider(
                                    color = colors.hairline,
                                    thickness = 0.5.dp,
                                    modifier = Modifier.padding(start = 58.dp, end = 16.dp)
                                )
                                ContactControlRow(
                                    icon = Icons.Outlined.DeleteOutline,
                                    iconTint = destructiveRed,
                                    title = "Delete Chat",
                                    subtitle = "Remove this conversation and its media",
                                    titleColor = destructiveRed,
                                    onClick = {
                                        FeedbackManager.playUiTap()
                                        onDeleteChat()
                                    },
                                    modifier = Modifier.testTag("contact_profile_delete_chat")
                                )
                            }
                        }
                    }

                    // 6. PRIVACY & SAFETY CARD (Block / Unblock + Report)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "PRIVACY & SAFETY",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            ),
                            color = colors.textSecondary,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                        MorganTonalCard(
                            containerColor = colors.surface,
                            cornerRadius = 22.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ContactControlRow(
                                icon = Icons.Outlined.Block,
                                iconTint = if (isBlockedByMe) colors.secondary else destructiveRed,
                                title = if (isBlockedByMe) "Unblock $displayName" else "Block $displayName",
                                subtitle = if (isBlockedByMe) {
                                    "Allow messages, calls, and game invites again"
                                } else {
                                    "Prevent messages, voice calls & game invites"
                                },
                                titleColor = if (isBlockedByMe) colors.secondary else destructiveRed,
                                onClick = {
                                    if (isBlockedByMe) {
                                        FeedbackManager.playUiSelect()
                                        onUnblockUser()
                                    } else {
                                        FeedbackManager.playUiTap()
                                        showBlockConfirm = true
                                    }
                                },
                                modifier = Modifier.testTag("contact_profile_block_button")
                            )
                            HorizontalDivider(
                                color = colors.hairline,
                                thickness = 0.5.dp,
                                modifier = Modifier.padding(start = 58.dp, end = 16.dp)
                            )
                            ContactControlRow(
                                icon = Icons.Outlined.Flag,
                                iconTint = destructiveRed,
                                title = "Report $displayName",
                                subtitle = "Flag spam, harassment, or suspicious activity",
                                titleColor = destructiveRed,
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    showReportSheet = true
                                },
                                modifier = Modifier.testTag("contact_profile_report_button")
                            )
                        }
                    }
                    }
                }
            }
        }
    }

    // Full-screen pinch-to-zoom avatar viewer
    if (avatarViewerOpen && avatarUrl.isNotBlank()) {
        FullScreenMediaViewer(
            items = listOf(MediaItem(url = avatarUrl, type = "image")),
            initialIndex = 0,
            senderName = displayName,
            timestampLabel = handleLabel,
            caption = "",
            onDismiss = { avatarViewerOpen = false }
        )
    }

    // Full-screen swipeable shared media viewer
    if (viewerStartIndex >= 0 && flatSharedMedia.isNotEmpty()) {
        val safeIdx = viewerStartIndex.coerceIn(0, flatSharedMedia.lastIndex)
        val firstMeta = flatSharedMedia[safeIdx]
        FullScreenMediaViewer(
            items = flatSharedMedia.map { it.first },
            initialIndex = safeIdx,
            senderName = firstMeta.second,
            timestampLabel = firstMeta.third,
            caption = "",
            onDismiss = { viewerStartIndex = -1 }
        )
    }

    // Full "See All" Shared Media Grid Modal
    if (showAllMediaModal) {
        Dialog(
            onDismissRequest = { showAllMediaModal = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.canvas).morganEngraving(colors, compact = true)
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { showAllMediaModal = false },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Close media gallery",
                            tint = colors.textPrimary
                        )
                    }
                    Text(
                        text = "Shared Media (${flatSharedMedia.size})",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textPrimary
                    )
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(
                        items = flatSharedMedia,
                        key = { index, triple -> "${triple.first.url}_$index" },
                        contentType = { _, triple -> if (triple.first.isVideo) "shared_video" else "shared_image" }
                    ) { index, (item, _, _) ->
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceElevated)
                                .clickable {
                                    FeedbackManager.playUiTap()
                                    viewerStartIndex = index
                                }
                        ) {
                            val gridThumbUrl = item.thumbnailUrl.ifBlank { item.url }
                            val gridDecodeVideo = item.isVideo && item.thumbnailUrl.isBlank()
                            MorganCachedImage(
                                url = gridThumbUrl,
                                fallbackUrl = if (item.thumbnailUrl.isNotBlank() && !item.isVideo) item.url else "",
                                targetSizeDp = 128.dp,
                                contentDescription = if (item.isVideo) "Video" else "Photo",
                                contentScale = ContentScale.Crop,
                                enableVideoFrameDecoder = gridDecodeVideo,
                                fallback = {
                                    Icon(
                                        imageVector = if (item.isVideo) Icons.Rounded.PlayArrow else Icons.Rounded.BrokenImage,
                                        contentDescription = null,
                                        tint = colors.textSecondary.copy(alpha = 0.45f),
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                            if (item.isVideo) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Inline Game Challenge Picker Sheet
    if (showGamePicker) {
        ModalBottomSheet(
            onDismissRequest = { showGamePicker = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Challenge $displayName",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary
                )
                Text(
                    text = "Choose a game lobby to invite them right now.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))
                val games = listOf(
                    Triple(0, "🎲 Ludo", "Classic 4-color board & live rivalry tracking"),
                    Triple(1, "🐍 Snakes & Ladders", "Fast climb with handcrafted themed boards"),
                    Triple(2, "♟️ Chess", "Full rules, clock & move history"),
                    Triple(3, "✏️ Dots & Boxes", "Tactical territory capture duel")
                )
                games.forEach { (hubIdx, gameTitle, gameSub) ->
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            showGamePicker = false
                            onChallengeGame(hubIdx)
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surfaceElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("contact_challenge_game_$hubIdx")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = gameTitle,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = gameSub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Inline Chat Theme Picker Sheet
    if (showThemePicker) {
        ModalBottomSheet(
            onDismissRequest = { showThemePicker = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Chat Theme",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary
                )
                MorganChatTheme.entries.forEach { option ->
                    val selected = chatTheme == option
                    val (previewCanvas, previewOutgoing) = chatThemePreviewColors(option)
                    Surface(
                        onClick = {
                            if (!selected) FeedbackManager.playUiSelect()
                            showThemePicker = false
                            onSelectChatTheme(option)
                            onShowSnackbar("Chat theme: ${option.displayLabel}")
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) colors.primaryContainer else colors.surfaceElevated,
                        border = if (selected) BorderStroke(1.2.dp, colors.primary) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_theme_option_${option.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(previewCanvas)
                                    .border(1.dp, colors.hairline, RoundedCornerShape(9.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(previewOutgoing)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = option.displayLabel,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = option.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            Icon(
                                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (selected) colors.primary else colors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Block Confirmation Dialog
    if (showMatchHistoryModal) {
        Dialog(
            onDismissRequest = { showMatchHistoryModal = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            com.example.history.GameHistoryScreen(
                onBack = { showMatchHistoryModal = false },
                initialFocusPlayerUid = contact.uid,
                initialFocusPlayerName = displayName
            )
        }
    }

    if (showBlockConfirm) {
        AlertDialog(
            onDismissRequest = { showBlockConfirm = false },
            containerColor = colors.surface,
            title = {
                Text(
                    text = "Block $displayName?",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = "They won't be able to send you messages, start 1-on-1 voice calls, or invite you to games. You can unblock them anytime in this profile or your Profile settings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBlockConfirm = false
                        FeedbackManager.dispatchUi(FeedbackEventKind.UI_DESTRUCTIVE_CONFIRM)
                        onBlockUser()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = destructiveRed,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("contact_block_confirm_button")
                ) {
                    Text("Block")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBlockConfirm = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    // Report User Bottom Sheet
    if (showReportSheet) {
        var selectedReason by remember { mutableStateOf(REPORT_REASONS.first()) }
        var extraNote by remember { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = { showReportSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Report $displayName",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textPrimary
                    )
                    IconButton(onClick = { showReportSheet = false }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = colors.textSecondary
                        )
                    }
                }
                Text(
                    text = "Select a reason for reporting this account. Your report is confidential.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    REPORT_REASONS.forEach { reason ->
                        val isPicked = selectedReason == reason
                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                selectedReason = reason
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isPicked) destructiveRed.copy(alpha = 0.14f) else colors.surfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                if (isPicked) destructiveRed.copy(alpha = 0.6f) else colors.hairline
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("report_reason_${reason.lowercase().replace(" ", "_")}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = reason,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isPicked) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = if (isPicked) destructiveRed else colors.textPrimary
                                )
                                Icon(
                                    imageVector = if (isPicked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (isPicked) destructiveRed else colors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = extraNote,
                    onValueChange = { if (it.length <= 400) extraNote = it },
                    label = { Text("Optional details") },
                    placeholder = { Text("Add any helpful context…") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("report_note_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showReportSheet = false },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            FeedbackManager.playUiTap()
                            showReportSheet = false
                            onReportUser(selectedReason, extraNote.trim())
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = destructiveRed,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("report_submit_button")
                    ) {
                        Text("Submit Report")
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileQuickActionTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    enabled: Boolean = true,
    isActive: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val tileBg = if (isActive) accent.copy(alpha = 0.16f) else colors.surface
    val border = if (isActive) BorderStroke(1.dp, accent.copy(alpha = 0.45f)) else BorderStroke(0.75.dp, colors.hairline)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = tileBg,
        border = border,
        modifier = modifier.alpha(if (enabled) 1f else 0.45f)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 13.dp, horizontal = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isActive) accent else colors.textPrimary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = if (isActive) accent else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ContactStatChip(
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceElevated)
            .padding(vertical = 10.dp, horizontal = 6.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold
            ).withTabularDigits(),
            color = accent
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ContactControlRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    titleColor: Color = MorganTheme.colors.textPrimary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(iconTint.copy(alpha = 0.14f))
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = null,
            tint = colors.textSecondary.copy(alpha = 0.65f),
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun ContactMiniMenuRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(17.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatProfileLastSeen(lastChangedMs: Long): String {
    if (lastChangedMs <= 0L) return ""
    val diffMs = (System.currentTimeMillis() - lastChangedMs).coerceAtLeast(0L)
    val mins = diffMs / 60_000L
    val hours = mins / 60L
    val days = hours / 24L
    return when {
        mins < 1L -> "Last seen just now"
        mins < 60L -> "Last seen ${mins}m ago"
        hours < 24L -> "Last seen ${hours}h ago"
        days < 7L -> "Last seen ${days}d ago"
        else -> {
            val formatted = Instant.ofEpochMilli(lastChangedMs)
                .atZone(ZoneId.systemDefault())
                .format(LAST_SEEN_DATE_FMT)
            "Last seen $formatted"
        }
    }
}
