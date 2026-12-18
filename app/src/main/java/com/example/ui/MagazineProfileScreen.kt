package com.example.ui

import com.example.BuildConfig
import com.example.ui.theme.morganArrival
import com.example.ui.components.BuiltInHeaderTheme
import com.example.ui.components.GyroParallaxController
import com.example.ui.components.MorganLogoBadge
import com.example.ui.components.SessionHeaderManager
import com.example.ui.components.TabHeaderArtwork
import com.example.ui.theme.safeCutoutTopPadding
import com.example.ui.theme.morganEngraving
import com.example.ui.theme.morganHorizon
import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.admin.SuperAdminIdentity
import com.example.data.ChatRoom
import com.example.data.ChatSchemaConstants
import com.example.data.FeedbackManager
import com.example.data.HeaderArtworkModes
import com.example.data.MorganChatTheme
import com.example.data.MorganLiveSyncService
import com.example.data.ThemeMode
import com.example.data.ThemeSettings
import com.example.data.UserPrivateDetails
import com.example.data.UserProfile
import com.example.data.UserSessionLog
import com.example.ui.components.ConnectionDiagnosticsDialog
import com.example.ui.components.FeedbackSettingsSection
import com.example.ui.components.MorganPillButton
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.components.MorganSquircleShape
import com.example.ui.components.MorganTonalCard
import com.example.ui.components.MorganTonalTextField
import com.example.ui.theme.CarnivalPrimary
import com.example.ui.theme.CarnivalSurface
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.EspressoCanvas
import com.example.ui.theme.EspressoPrimary
import com.example.ui.theme.MorganHeaderIconButton
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.OatCanvas
import com.example.ui.theme.OatPrimary
import com.example.ui.theme.chatThemePreviewColors
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.morganColorsForMode
import com.example.ui.theme.withTabularDigits
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MagazineProfileScreen(
    userProfile: UserProfile?,
    privateDetails: UserPrivateDetails?,
    recentSessions: List<UserSessionLog>,
    chats: List<ChatRoom>,
    themeSettings: ThemeSettings,
    isUploadingAvatar: Boolean,
    isVerifyingGmail: Boolean,
    onUploadAvatar: (Uri) -> Unit,
    onVerifyGmail: () -> Unit,
    onCheckGmailStatus: () -> Unit,
    onEditProfile: () -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectChatTheme: (MorganChatTheme) -> Unit = {},
    onSelectHeaderArtwork: (String) -> Unit = {},
    onSignOut: () -> Unit,
    isAdminModeActive: Boolean = false,
    onOpenAdminPanel: () -> Unit = {},
    isSavingAccountSetup: Boolean = false,
    accountSetupError: String? = null,
    onClearAccountSetupError: () -> Unit = {},
    onSaveAccountSetupDetails: (
        displayName: String,
        contactEmail: String,
        phoneNumber: String,
        dateOfBirth: String,
        gender: String,
        city: String,
        bio: String,
        onSuccess: () -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    isUpdatingPassword: Boolean = false,
    passwordUpdateError: String? = null,
    onClearPasswordUpdateError: () -> Unit = {},
    onUpdatePassword: (
        currentPassword: String,
        newPassword: String,
        confirmNewPassword: String,
        onSuccess: () -> Unit
    ) -> Unit = { _, _, _, _ -> },
    blockedUsers: List<UserProfile> = emptyList(),
    onUnblockUser: (UserProfile) -> Unit = {},
    hoistedOfflineCacheBytes: Long? = null,
    isClearingOfflineCache: Boolean = false,
    onClearOfflineTempCaches: (() -> Unit)? = null,
    onOpenChessHub: () -> Unit = {},
    onOpenStrikePitchHub: () -> Unit = {},
    followersCount: Int = userProfile?.followersCount ?: 0,
    followingCount: Int = userProfile?.followingCount ?: 0,
    onOpenFollowersSheet: (initialTab: Int) -> Unit = {},
    onUpdateQuickBio: (String, () -> Unit) -> Unit = { _, done -> done() },
    onToggleShowInWorld: (Boolean) -> Unit = {},
    selectedTabIndex: Int = 3,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val context = LocalContext.current
    var showDiagnostics by remember { mutableStateOf(false) }
    var showChatThemes by remember { mutableStateOf(false) }
    var showGames by remember { mutableStateOf(false) }
    var showAppearance by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }
    var showFeedbackDetails by remember { mutableStateOf(false) }
    var showSystemTools by remember { mutableStateOf(false) }
    var showPushDetails by remember { mutableStateOf(false) }
    var showAccountSetupDialog by remember { mutableStateOf(false) }
    var showUpdatePasswordDialog by remember { mutableStateOf(false) }
    var showBlockedUsersSheet by remember { mutableStateOf(false) }
    var showCareerFlexCard by remember { mutableStateOf(false) }
    var showQuickBioDialog by remember { mutableStateOf(false) }
    var quickBioDraft by remember(userProfile?.bio) { mutableStateOf(userProfile?.bio.orEmpty()) }
    var isSavingQuickBio by remember { mutableStateOf(false) }
    var selectedReviewMatch by remember { mutableStateOf<com.example.data.ChessMatchSummary?>(null) }
    var avatarPickerError by remember { mutableStateOf<String?>(null) }

    remember(context) {
        SessionHeaderManager.ensureSessionInitialized(context)
        true
    }
    val availableHeaderEntries by SessionHeaderManager.availableEntries.collectAsStateWithLifecycle()
    val selectedOverrideEntry by SessionHeaderManager.selectedOverrideEntry.collectAsStateWithLifecycle()
    val activeHeaderEntry by SessionHeaderManager.activeEntry.collectAsStateWithLifecycle()

    val resolvedContactEmail = userProfile?.contactEmail?.takeIf { it.isNotBlank() }
        ?: privateDetails?.gmail?.takeIf { it.isNotBlank() }
        ?: ""
    val resolvedPhone = userProfile?.phoneNumber?.takeIf { it.isNotBlank() }
        ?: privateDetails?.phoneNumber?.takeIf { it.isNotBlank() }
        ?: ""
    val resolvedDob = userProfile?.dateOfBirth?.takeIf { it.isNotBlank() }
        ?: privateDetails?.dateOfBirth?.takeIf { it.isNotBlank() }
        ?: ""
    val resolvedGender = userProfile?.gender?.takeIf { it.isNotBlank() }
        ?: privateDetails?.gender?.takeIf { it.isNotBlank() }
        ?: ""
    val resolvedCity = userProfile?.city?.takeIf { it.isNotBlank() }
        ?: privateDetails?.city?.takeIf { it.isNotBlank() }
        ?: ""
    val resolvedBio = userProfile?.bio?.trim().orEmpty()

    val setupFilledCount = listOf(
        resolvedContactEmail,
        resolvedPhone,
        resolvedDob,
        resolvedGender,
        resolvedCity,
        resolvedBio
    ).count { it.isNotBlank() }
    val accountSetupCompleted = setupFilledCount >= 6 || (
        userProfile?.accountSetupCompleted == true &&
            resolvedContactEmail.isNotBlank() &&
            resolvedPhone.isNotBlank() &&
            resolvedDob.isNotBlank()
        )

    val displayName = userProfile?.displayName?.ifBlank { "Morgan Member" } ?: "Morgan Member"
    val handle = userProfile?.handleLabel ?: "@morgan"
    val statusMsg = userProfile?.statusMessage.orEmpty()
    val interests = userProfile?.interests?.takeIf { it.isNotEmpty() }
        ?: ChatWorkspaceViewModel.DEFAULT_PROFILE_INTERESTS

    val ludoStats = userProfile?.effectiveLudoStats ?: com.example.data.LudoProfileStats()
    val ludoWins = ludoStats.gamesWon
    val ludoMatches = ludoStats.gamesPlayed
    val friendsCount = chats.count { !it.isGroup }.let { direct -> if (direct > 0) direct else chats.size }
    val rankLabel = when {
        ludoWins >= 25 -> "Grandmaster"
        ludoWins >= 10 -> "Arena Captain"
        ludoWins >= 3 -> "Table Regular"
        ludoWins >= 1 -> "First Winner"
        else -> "Ludo Challenger"
    }

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            avatarPickerError = null
            onUploadAvatar(uri)
        }
    }

    val soundEnabled by FeedbackManager.soundEnabled.collectAsStateWithLifecycle()
    val hapticsEnabled by FeedbackManager.hapticsEnabled.collectAsStateWithLifecycle()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 124.dp + com.example.ui.components.LocalBottomMiniPlayerPadding.current)
                .testTag("magazine_profile_screen")
        ) {
            // 1. Open Header Backdrop Stage (safeTop + 296.dp) showcasing the wallpaper cleanly above & behind the frosted Profile/Followers card
            Box(
                modifier = Modifier.fillMaxWidth()
            ) {
                TabHeaderArtwork(
                    tabOffset = 3,
                    bottomFadeColor = colors.canvas,
                    selectedTabIndex = selectedTabIndex,
                    height = 296.dp,
                    extraFadeTail = 0.dp,
                    isDarkSurface = colors.isDark,
                    fadeStartFraction = 0.72f,
                    fadeMidFraction = 0.91f,
                    topScrimScale = 0.65f,
                    horizontalScrimScale = 0.55f,
                    enableGyroParallax = true,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
                Column(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .safeCutoutTopPadding(extraTop = 14.dp)
                            .padding(horizontal = 20.dp)
                    ) {
                        // Editorial Header: "Profile" on left, compact Admin (34dp) + Theme Toggle (38dp) on right
                        Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                Text(
                    text = "Profile",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontFamily = com.example.ui.theme.MorganEditorial,
                        fontWeight = FontWeight.Bold,
                        fontSize = 32.sp,
                        letterSpacing = (-0.5).sp
                    ),
                    color = colors.textPrimary,
                    maxLines = 1
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (SuperAdminIdentity.isSuperAdminUser(userProfile)) {
                        val adminPillBg = if (isAdminModeActive) {
                            colors.primary
                        } else if (colors.isDark) {
                            Color(0xFF2B211B)
                        } else {
                            Color(0xFFF6E7D4)
                        }
                        val adminPillFg = if (isAdminModeActive) {
                            Color(0xFFFFF8F2)
                        } else if (colors.isDark) {
                            Color(0xFFF3D18E)
                        } else {
                            Color(0xFF9A5B14)
                        }
                        val adminPillBorder = if (isAdminModeActive) {
                            Color(0x33FFFFFF)
                        } else {
                            colors.accentGold.copy(alpha = 0.42f)
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = adminPillBg,
                            border = BorderStroke(1.dp, adminPillBorder),
                            shadowElevation = 0.dp,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(34.dp)
                                .wrapContentWidth()
                                .clip(RoundedCornerShape(999.dp))
                                .morganBounceClick(
                                    pressedScale = 0.92f,
                                    playSound = true,
                                    onClick = onOpenAdminPanel
                                )
                                .testTag("profile_header_admin_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VerifiedUser,
                                    contentDescription = stringResource(R.string.admin_panel_title),
                                    tint = adminPillFg,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Admin",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = adminPillFg,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    if (showCareerFlexCard) {
                        val careerData = remember(userProfile, friendsCount, rankLabel) {
                            com.example.ui.flex.FlexCardData.CareerProfileFlex.fromUserProfile(
                                userProfile = userProfile,
                                friendsCount = friendsCount,
                                rankTitle = rankLabel
                            )
                        }
                        com.example.ui.flex.FlexCardPreviewSheet(
                            data = careerData,
                            onDismiss = { showCareerFlexCard = false }
                        )
                    }

                    MorganHeaderIconButton(
                        icon = if (colors.isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                        contentDescription = stringResource(R.string.chats_theme_toggle_desc),
                        tint = if (colors.isDark) Color(0xFFF3D18E) else colors.primary,
                        buttonSize = 38.dp,
                        iconSize = 18.dp,
                        onClick = {
                            val nextMode = themeSettings.themeMode.next()
                            onSelectThemeMode(nextMode)
                            SessionHeaderManager.syncWithThemeMode(context, nextMode)
                        },
                        modifier = Modifier.testTag("profile_header_theme_toggle")
                    )
                        }
                    }
                    }
                    Spacer(modifier = Modifier.height(52.dp))

                    // Editorial theme-matched quote nestled into the left scenic vignette of the stage
                    val isLightCrescent = !colors.isDark && activeHeaderEntry.theme == BuiltInHeaderTheme.CRESCENT_SKY
                    val quoteInk = if (isLightCrescent) colors.textPrimary else Color(0xFFF5F0E6)
                    val quoteShadow = if (isLightCrescent) {
                        Shadow(color = colors.canvas.copy(alpha = 0.85f), offset = Offset(0f, 1f), blurRadius = 4f)
                    } else {
                        Shadow(color = Color(0xD9000000), offset = Offset(0f, 1.5f), blurRadius = 8f)
                    }
                    AnimatedContent(
                        targetState = activeHeaderEntry,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "profile_theme_quote_transition",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .testTag("profile_theme_quote")
                    ) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth(0.74f)
                                .padding(end = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(2.5.dp)
                                    .height(48.dp)
                                    .clip(CircleShape)
                                    .background(entry.accentColor.copy(alpha = 0.9f))
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "“${entry.quote}”",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = com.example.ui.theme.MorganEditorial,
                                        fontStyle = FontStyle.Italic,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 13.5.sp,
                                        lineHeight = 19.sp,
                                        shadow = quoteShadow
                                    ),
                                    color = quoteInk.copy(alpha = 0.94f),
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = entry.quoteTag,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.5.sp,
                                        letterSpacing = 1.1.sp,
                                        shadow = quoteShadow
                                    ),
                                    color = entry.accentColor,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    // Profile Body Cards (starts cleanly below scenic stage; translucent hero card blends over wallpaper fade)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
            // 2. Frosted Translucent Social Identity Hero Card
            val totalMatchesCount = userProfile?.totalMatchesPlayed ?: ludoMatches
            MorganTonalCard(
                containerColor = colors.surface.copy(alpha = if (colors.isDark) 0.78f else 0.86f),
                cornerRadius = 20.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.morganEngraving(colors, compact = true).morganArrival().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Top Row: 68.dp Squircle Avatar + 3-column Tabular Stats (Followers | Following | Matches)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .width(84.dp)
                                .clickable(enabled = !isUploadingAvatar) {
                                    FeedbackManager.playUiTap()
                                    avatarPickerError = null
                                    runCatching {
                                        avatarPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }.onFailure {
                                        avatarPickerError = "Photo picker unavailable. Try again later."
                                    }
                                }
                                .testTag("profile_upload_avatar_button"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(modifier = Modifier.size(70.dp)) {
                                MorganSquircleAvatar(
                                    name = displayName,
                                    photoUrl = userProfile?.photoURL.orEmpty(),
                                    size = 68.dp,
                                    seed = userProfile?.uid?.ifBlank { displayName } ?: displayName,
                                    isOnline = true
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = colors.primary,
                                    border = BorderStroke(1.5.dp, colors.surface),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(22.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (isUploadingAvatar) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(11.dp),
                                                strokeWidth = 2.dp,
                                                color = colors.onPrimary
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.AddAPhoto,
                                                contentDescription = stringResource(R.string.profile_upload_avatar_desc),
                                                tint = colors.onPrimary,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Text(
                                text = if (isUploadingAvatar) "Uploading…" else "Change photo",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = if (isUploadingAvatar) colors.textSecondary else colors.primary,
                                maxLines = 1
                            )
                        }

                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            InstagramProfileStatColumn(
                                count = followersCount,
                                label = "Followers",
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onOpenFollowersSheet(0)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_followers_stat")
                            )
                            InstagramProfileStatColumn(
                                count = followingCount,
                                label = "Following",
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onOpenFollowersSheet(1)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_following_stat")
                            )
                            InstagramProfileStatColumn(
                                count = totalMatchesCount,
                                label = "Matches",
                                onClick = null,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_matches_stat")
                            )
                        }
                    }

                    avatarPickerError?.let { error ->
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            modifier = Modifier.testTag("profile_avatar_picker_error")
                        )
                    }

                    // Name, @handle, rank badge, and inline-editable Bio
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = DisplayFontFamily,
                                fontSize = 19.sp,
                                lineHeight = 23.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = colors.surfaceElevated
                            ) {
                                Text(
                                    text = handle,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }

                            Surface(
                                shape = CircleShape,
                                color = colors.primaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.EmojiEvents,
                                        contentDescription = null,
                                        tint = colors.accentGold,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = rankLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = colors.primary
                                    )
                                }
                            }
                        }

                        if (statusMsg.isNotBlank()) {
                            Text(
                                text = statusMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    FeedbackManager.playUiTap()
                                    quickBioDraft = resolvedBio
                                    showQuickBioDialog = true
                                }
                                .padding(vertical = 2.dp)
                                .testTag("profile_quick_bio_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = resolvedBio.ifBlank { "Add a short bio so people in World know you…" },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    lineHeight = 17.sp
                                ),
                                color = if (resolvedBio.isNotBlank()) {
                                    colors.textPrimary.copy(alpha = 0.88f)
                                } else {
                                    colors.textSecondary.copy(alpha = 0.72f)
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Edit bio",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    // Split Social Action Buttons: [ Edit Profile ] | [ Flex Card ]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                FeedbackManager.playUiTap()
                                onEditProfile()
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.hairline),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .testTag("profile_split_edit_button")
                        ) {
                            Text(
                                text = "Edit Profile",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.textPrimary,
                                maxLines = 1
                            )
                        }

                        Button(
                            onClick = {
                                FeedbackManager.playUiTap()
                                showCareerFlexCard = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .testTag("profile_split_flex_card_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Flex Card",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1
                            )
                        }
                    }

                    if (interests.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            interests.take(6).forEach { tag ->
                                Surface(
                                    onClick = {
                                        FeedbackManager.playUiTap()
                                        onEditProfile()
                                    },
                                    shape = CircleShape,
                                    color = colors.surfaceElevated,
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 10.dp)
                                    ) {
                                        Text(
                                            text = if (tag.startsWith("#")) tag else "#$tag",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = colors.textSecondary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (showQuickBioDialog) {
                AlertDialog(
                    onDismissRequest = { if (!isSavingQuickBio) showQuickBioDialog = false },
                    containerColor = colors.surface,
                    title = {
                        Text(
                            text = "Edit Bio",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.textPrimary
                        )
                    },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            MorganTonalTextField(
                                value = quickBioDraft,
                                onValueChange = { if (it.length <= 160) quickBioDraft = it },
                                placeholder = "Tell people a bit about yourself...",
                                singleLine = false,
                                maxLines = 4,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_quick_bio_input")
                            )
                            Text(
                                text = "${quickBioDraft.length}/160",
                                style = MaterialTheme.typography.labelSmall.withTabularDigits(),
                                color = colors.textSecondary
                            )
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                isSavingQuickBio = true
                                onUpdateQuickBio(quickBioDraft.trim()) {
                                    isSavingQuickBio = false
                                    showQuickBioDialog = false
                                }
                            },
                            enabled = !isSavingQuickBio,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary
                            ),
                            modifier = Modifier.testTag("profile_quick_bio_save")
                        ) {
                            Text(if (isSavingQuickBio) "Saving…" else "Save")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { showQuickBioDialog = false },
                            enabled = !isSavingQuickBio
                        ) {
                            Text("Cancel", color = colors.textSecondary)
                        }
                    }
                )
            }

            SettingsDisclosureRow(
                title = "Games",
                subtitle = "Ludo, Chess, Strike Pitch, Snakes & Dots stats & match history",
                expanded = showGames,
                onClick = { showGames = !showGames },
                tag = "profile_games_disclosure"
            )
            if (showGames) {
                // 3. 3-Tile Stat Trio (Ludo Wins, Matches, Friends) with tabular digits
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ProfileMetricTile(
                        value = ludoWins.toString(),
                        label = "Ludo Wins",
                        accentColor = colors.accentGold,
                        modifier = Modifier.weight(1f)
                    )
                    ProfileMetricTile(
                        value = ludoMatches.toString(),
                        label = "Matches",
                        accentColor = colors.primary,
                        modifier = Modifier.weight(1f)
                    )
                    ProfileMetricTile(
                        value = friendsCount.toString(),
                        label = "Friends",
                        accentColor = colors.secondary,
                        modifier = Modifier.weight(1f)
                    )
                }

                // 3b. Persistent Ludo Stats 4-Column Card (Games, Win %, Cuts, Streak)
                MorganTonalCard(
                    containerColor = colors.surface,
                    cornerRadius = 20.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_ludo_stats_card")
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
                                text = "🎲 Ludo Stats",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Best streak: ${ludoStats.bestWinStreak} 🔥",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold).withTabularDigits(),
                                color = colors.accentGold
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ProfileMetricTile(
                                value = ludoStats.gamesPlayed.toString(),
                                label = "Games",
                                accentColor = colors.primary,
                                modifier = Modifier.weight(1f)
                            )
                            ProfileMetricTile(
                                value = "${ludoStats.winPercent}%",
                                label = "Win %",
                                accentColor = colors.accentGold,
                                modifier = Modifier.weight(1f)
                            )
                            ProfileMetricTile(
                                value = ludoStats.totalCuts.toString(),
                                label = "Cuts",
                                accentColor = colors.danger,
                                modifier = Modifier.weight(1f)
                            )
                            ProfileMetricTile(
                                value = ludoStats.currentWinStreak.toString(),
                                label = "Streak 🔥",
                                accentColor = colors.secondary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // 3c. Persistent Chess Career Card (always visible even at 0 games; ELO, W/D/L, Accuracy, Move Quality & Recent Matches)
                val chessStats = userProfile?.effectiveChessStats ?: com.example.data.ChessProfileStats()
                MorganTonalCard(
                    containerColor = colors.surface,
                    cornerRadius = 20.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_chess_career_card")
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
                                    text = "♟️ Chess Career",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = DisplayFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = colors.textPrimary
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = colors.primaryContainer
                                ) {
                                    Text(
                                        text = "${chessStats.eloRating} ELO",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold)
                                            .withTabularDigits(),
                                        color = colors.primary,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Surface(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onOpenChessHub()
                                },
                                shape = CircleShape,
                                color = colors.secondaryContainer,
                                modifier = Modifier.testTag("profile_chess_play_cta")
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
                            ProfileMetricTile(
                                value = "${chessStats.wins}W·${chessStats.draws}D·${chessStats.losses}L",
                                label = "Record",
                                accentColor = colors.primary,
                                modifier = Modifier.weight(1.35f)
                            )
                            ProfileMetricTile(
                                value = if (chessStats.gamesPlayed > 0) "${chessStats.avgAccuracyPercent}%" else "—",
                                label = "Avg Accuracy",
                                accentColor = colors.secondary,
                                modifier = Modifier.weight(1f)
                            )
                            ProfileMetricTile(
                                value = chessStats.gamesPlayed.toString(),
                                label = "Matches",
                                accentColor = colors.accentGold,
                                modifier = Modifier.weight(0.85f)
                            )
                        }

                        // Brilliant / Great / Best Move Counters
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.surfaceElevated,
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = "!! ${chessStats.brilliantMoves}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold)
                                            .withTabularDigits(),
                                        color = Color(0xFF22D3EE)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Brilliant",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.surfaceElevated,
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = "! ${chessStats.greatMoves}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold)
                                            .withTabularDigits(),
                                        color = Color(0xFF60A5FA)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Great",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.surfaceElevated,
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = "★ ${chessStats.bestMoves}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold)
                                            .withTabularDigits(),
                                        color = Color(0xFF4ADE80)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Best",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (chessStats.recentMatches.isNotEmpty()) {
                            HorizontalDivider(color = colors.hairline, thickness = 0.6.dp)
                            Text(
                                text = "RECENT MATCHES",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp
                                ),
                                color = colors.textSecondary
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                chessStats.recentMatches.take(4).forEachIndexed { idx, match ->
                                    val resultColor = when (match.result.uppercase()) {
                                        "WIN" -> Color(0xFF4ADE80)
                                        "DRAW" -> colors.accentGold
                                        else -> Color(0xFFFF6B6B)
                                    }
                                    val deltaText = when {
                                        match.eloDelta > 0 -> "+${match.eloDelta}"
                                        else -> "${match.eloDelta}"
                                    }
                                    Surface(
                                        onClick = {
                                            FeedbackManager.playUiTap()
                                            selectedReviewMatch = match
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        color = colors.surfaceElevated,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("profile_chess_recent_match_$idx")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = resultColor.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = match.result.take(1).uppercase(),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                                    color = resultColor,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "vs ${match.opponentName.ifBlank { "Opponent" }}",
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                    color = colors.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${match.accuracyPercent}% accuracy · ${match.timeControl}",
                                                    style = MaterialTheme.typography.labelSmall.withTabularDigits(),
                                                    color = colors.textSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = deltaText,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                                    .withTabularDigits(),
                                                color = resultColor
                                            )
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                                contentDescription = "Review match",
                                                tint = colors.textSecondary.copy(alpha = 0.65f),
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "Finish an online Chess match to record your ELO rating, accuracy, and match reviews.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }

                // 3d. Persistent Strike Pitch Career Card (W-L, Goals For/Against, Win %, Streak & Recent Matches)
                val strikeStats = userProfile?.effectiveStrikePitchStats ?: com.example.data.StrikePitchProfileStats()
                MorganTonalCard(
                    containerColor = colors.surface,
                    cornerRadius = 20.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_strike_pitch_stats_card")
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "⚽ Strike Pitch Career",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = DisplayFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "${strikeStats.goalsScored} Goals Scored · ${strikeStats.goalsConceded} Conceded",
                                    style = MaterialTheme.typography.labelSmall.withTabularDigits(),
                                    color = colors.textSecondary
                                )
                            }
                            MorganPillButton(
                                text = "Play →",
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onOpenStrikePitchHub()
                                },
                                modifier = Modifier.testTag("profile_open_strike_pitch_button")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ProfileMetricTile(
                                value = "${strikeStats.wins}W·${strikeStats.losses}L",
                                label = "Record",
                                accentColor = Color(0xFF4ADE80),
                                modifier = Modifier.weight(1f)
                            )
                            ProfileMetricTile(
                                value = if (strikeStats.gamesPlayed > 0) "${strikeStats.winPercent}%" else "—",
                                label = "Win Rate",
                                accentColor = colors.primary,
                                modifier = Modifier.weight(1f)
                            )
                            ProfileMetricTile(
                                value = "${strikeStats.bestWinStreak}",
                                label = "Best Streak",
                                accentColor = colors.accentGold,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (strikeStats.totalShots > 0 || strikeStats.totalSaves > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Total Shots: ${strikeStats.totalShots}",
                                    style = MaterialTheme.typography.labelSmall.withTabularDigits(),
                                    color = colors.textSecondary
                                )
                                Text(
                                    text = "Keeper Saves: ${strikeStats.totalSaves}",
                                    style = MaterialTheme.typography.labelSmall.withTabularDigits(),
                                    color = colors.textSecondary
                                )
                            }
                        }

                        if (strikeStats.recentMatches.isNotEmpty()) {
                            HorizontalDivider(color = colors.hairline, thickness = 0.6.dp)
                            Text(
                                text = "RECENT MATCHES",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp
                                ),
                                color = colors.textSecondary
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                strikeStats.recentMatches.take(4).forEachIndexed { idx, match ->
                                    val didWin = match.result.equals("WIN", ignoreCase = true)
                                    val resColor = if (didWin) Color(0xFF4ADE80) else Color(0xFFFF6B6B)
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = colors.surfaceElevated,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("profile_strike_recent_match_$idx")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = resColor.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = if (didWin) "W" else "L",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                                    color = resColor,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "vs ${match.opponentName.ifBlank { "Opponent" }}",
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                    color = colors.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${match.stadium.ifBlank { "Arena" }} · ${match.formatBadge.ifBlank { "FT5" }} · ${if (match.isOnline) "Online" else "1P AI"}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.textSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = "${match.myScore} - ${match.opponentScore}",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold)
                                                    .withTabularDigits(),
                                                color = resColor
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "Play a Strike Pitch match (1P AI or 2P Online) to record goals, streaks & match results.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }

            }

            // 4. Guided Set Up Account Progress Card
            MorganTonalCard(
                containerColor = if (accountSetupCompleted) colors.surface else colors.primaryContainer.copy(alpha = if (colors.isDark) 0.55f else 0.72f),
                cornerRadius = 20.dp,
                onClick = {
                    onClearAccountSetupError()
                    showAccountSetupDialog = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_account_setup_card")
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsSquircleIcon(
                            icon = Icons.Rounded.Badge,
                            tint = colors.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (accountSetupCompleted) "Account Details Complete" else "Set Up Account",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "$setupFilledCount of 6 details added",
                                style = MaterialTheme.typography.labelMedium.withTabularDigits(),
                                color = colors.textSecondary
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (accountSetupCompleted) colors.surfaceElevated else colors.primary
                        ) {
                            Text(
                                text = if (accountSetupCompleted) "Edit" else "Continue",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (accountSetupCompleted) colors.textPrimary else colors.onPrimary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { (setupFilledCount / 6f).coerceIn(0.08f, 1f) },
                        color = if (accountSetupCompleted) colors.secondary else colors.primary,
                        trackColor = colors.surfaceElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                    )
                }
            }

            SettingsDisclosureRow(
                title = "Appearance",
                subtitle = "App and chat themes",
                expanded = showAppearance,
                onClick = { showAppearance = !showAppearance },
                tag = "profile_appearance_disclosure"
            )
            if (showAppearance) {
                // 5. Appearance Settings — strictly separated into Global App Theme & Chat Window Theme
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionLabel("App Theme")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AppearancePillCard(
                            title = "Ran",
                            subtitle = "Default · Ink, vermilion and gold",
                            swatchBg = EspressoCanvas,
                            swatchAccent = EspressoPrimary,
                            selected = themeSettings.themeMode == ThemeMode.ESPRESSO_DARK,
                            onClick = {
                                if (themeSettings.themeMode != ThemeMode.ESPRESSO_DARK) {
                                    FeedbackManager.playUiSelect()
                                }
                                onSelectThemeMode(ThemeMode.ESPRESSO_DARK)
                                SessionHeaderManager.syncWithThemeMode(context, ThemeMode.ESPRESSO_DARK)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("profile_theme_noir_card")
                        )
                        AppearancePillCard(
                            title = "Rice Paper",
                            subtitle = "Ivory, cinnabar and cobalt",
                            swatchBg = OatCanvas,
                            swatchAccent = OatPrimary,
                            selected = themeSettings.themeMode == ThemeMode.OAT_LIGHT,
                            onClick = {
                                if (themeSettings.themeMode != ThemeMode.OAT_LIGHT) {
                                    FeedbackManager.playUiSelect()
                                }
                                onSelectThemeMode(ThemeMode.OAT_LIGHT)
                                SessionHeaderManager.syncWithThemeMode(context, ThemeMode.OAT_LIGHT)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("profile_theme_oat_card")
                        )
                    }

                    SectionLabel("Cinematic & Anime Themes")
                    val selectTheme: (ThemeMode) -> Unit = { picked ->
                        if (themeSettings.themeMode != picked) {
                            FeedbackManager.playUiSelect()
                            onSelectThemeMode(picked)
                        }
                        SessionHeaderManager.syncWithThemeMode(context, picked)
                    }
                    AppearancePillCard(
                        title = "Avengers: Doomsday",
                        subtitle = ThemeMode.DOOMSDAY.subtitle,
                        swatchBg = morganColorsForMode(ThemeMode.DOOMSDAY).canvas,
                        swatchAccent = morganColorsForMode(ThemeMode.DOOMSDAY).primary,
                        selected = themeSettings.themeMode == ThemeMode.DOOMSDAY,
                        onClick = { selectTheme(ThemeMode.DOOMSDAY) },
                        modifier = Modifier.fillMaxWidth().testTag("profile_theme_doomsday_card")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val narutoPalette = morganColorsForMode(ThemeMode.NARUTO)
                        AppearancePillCard(
                            title = ThemeMode.NARUTO.fullTitle,
                            subtitle = ThemeMode.NARUTO.subtitle,
                            swatchBg = narutoPalette.canvas,
                            swatchAccent = narutoPalette.primary,
                            selected = themeSettings.themeMode == ThemeMode.NARUTO,
                            onClick = { selectTheme(ThemeMode.NARUTO) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("profile_theme_naruto_card")
                        )
                        val dunePalette = morganColorsForMode(ThemeMode.DUNE)
                        AppearancePillCard(
                            title = ThemeMode.DUNE.fullTitle,
                            subtitle = ThemeMode.DUNE.subtitle,
                            swatchBg = dunePalette.canvas,
                            swatchAccent = dunePalette.primary,
                            selected = themeSettings.themeMode == ThemeMode.DUNE,
                            onClick = { selectTheme(ThemeMode.DUNE) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("profile_theme_dune_card")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val lotrPalette = morganColorsForMode(ThemeMode.LOTR)
                        AppearancePillCard(
                            title = ThemeMode.LOTR.fullTitle,
                            subtitle = ThemeMode.LOTR.subtitle,
                            swatchBg = lotrPalette.canvas,
                            swatchAccent = lotrPalette.primary,
                            selected = themeSettings.themeMode == ThemeMode.LOTR,
                            onClick = { selectTheme(ThemeMode.LOTR) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("profile_theme_lotr_card")
                        )
                        val inceptionPalette = morganColorsForMode(ThemeMode.INCEPTION)
                        AppearancePillCard(
                            title = ThemeMode.INCEPTION.fullTitle,
                            subtitle = ThemeMode.INCEPTION.subtitle,
                            swatchBg = inceptionPalette.canvas,
                            swatchAccent = inceptionPalette.primary,
                            selected = themeSettings.themeMode == ThemeMode.INCEPTION,
                            onClick = { selectTheme(ThemeMode.INCEPTION) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("profile_theme_inception_card")
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    SettingsDisclosureRow(
                        title = "Chat window themes",
                        subtitle = "${themeSettings.chatTheme.displayLabel} · Change chat appearance",
                        expanded = showChatThemes,
                        onClick = { showChatThemes = !showChatThemes },
                        tag = "profile_chat_themes_disclosure"
                    )
                    if (showChatThemes) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        MorganChatTheme.entries.chunked(2).forEach { rowOptions ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowOptions.forEach { option ->
                                    val (previewCanvas, previewOutgoing) = chatThemePreviewColors(option)
                                    AppearancePillCard(
                                        title = option.displayLabel,
                                        subtitle = option.subtitle,
                                        swatchBg = previewCanvas,
                                        swatchAccent = previewOutgoing,
                                        selected = themeSettings.chatTheme == option,
                                        onClick = {
                                            if (themeSettings.chatTheme != option) {
                                                FeedbackManager.playUiSelect()
                                            }
                                            onSelectChatTheme(option)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("chat_theme_option_${option.name.lowercase()}")
                                    )
                                }
                                if (rowOptions.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

            }

            // 5.5 Compact Header Theme Switcher (Auto on App Open / Interactive Animated & Custom Photo Headers)
            val currentHeaderSubtitle = remember(selectedOverrideEntry, activeHeaderEntry) {
                if (selectedOverrideEntry == null) {
                    "Auto on App Open · ${activeHeaderEntry.displayName}"
                } else {
                    "${activeHeaderEntry.displayName} · ${activeHeaderEntry.subtitle}"
                }
            }
            MorganTonalCard(
                containerColor = colors.surface,
                cornerRadius = 20.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_header_artwork_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SettingsSquircleIcon(
                            icon = Icons.Rounded.AutoAwesome,
                            tint = colors.accentGold
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Header Theme",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.textPrimary
                            )
                            Text(
                                text = currentHeaderSubtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HeaderArtworkChip(
                            label = "Auto on App Open",
                            selected = selectedOverrideEntry == null,
                            onClick = {
                                FeedbackManager.playUiSelect()
                                SessionHeaderManager.setOverride(context, null)
                                onSelectHeaderArtwork(HeaderArtworkModes.AUTO)
                            },
                            testTag = "header_artwork_chip_auto"
                        )
                        availableHeaderEntries.forEach { entry ->
                            HeaderArtworkChip(
                                label = entry.displayName,
                                selected = selectedOverrideEntry?.id == entry.id,
                                onClick = {
                                    FeedbackManager.playUiSelect()
                                    SessionHeaderManager.setOverride(context, entry)
                                },
                                testTag = "header_artwork_chip_${entry.id.lowercase().replace(':', '_')}"
                            )
                        }
                    }
                }

                InsetHairlineDivider()

                remember(context) {
                    GyroParallaxController.ensureInitialized(context)
                    true
                }
                val motionWallpaperEnabled by GyroParallaxController.isEnabled.collectAsStateWithLifecycle()
                SettingsSwitchRow(
                    icon = Icons.Rounded.Layers,
                    iconTint = colors.primary,
                    title = "3D Motion Wallpaper",
                    subtitle = if (motionWallpaperEnabled) {
                        "Tilt phone to shift header sky & depth layers"
                    } else {
                        "Motion parallax paused for stationary headers"
                    },
                    checked = motionWallpaperEnabled,
                    onCheckedChange = { enabled ->
                        FeedbackManager.playUiSelect()
                        GyroParallaxController.setEnabled(context, enabled)
                    },
                    switchTag = "profile_gyro_motion_wallpaper_switch"
                )
            }

            // 6. Inset Grouped Settings Block: Account & Security
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Account & Security")
                MorganTonalCard(
                    containerColor = colors.surface,
                    cornerRadius = 20.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SettingsActionRow(
                        icon = Icons.Rounded.Key,
                        iconTint = colors.primary,
                        title = "Update Password",
                        subtitle = "Change your sign-in password securely",
                        onClick = {
                            onClearPasswordUpdateError()
                            showUpdatePasswordDialog = true
                        },
                        modifier = Modifier.testTag("profile_update_password_card")
                    )

                    InsetHairlineDivider()

                    val blockedCount = blockedUsers.size
                    SettingsActionRow(
                        icon = Icons.Outlined.Block,
                        iconTint = if (blockedCount > 0) Color(0xFFFF646E) else colors.textSecondary,
                        title = "Blocked Users ($blockedCount)",
                        subtitle = if (blockedCount == 0) {
                            "Manage people you've blocked"
                        } else {
                            "$blockedCount ${if (blockedCount == 1) "account" else "accounts"} blocked — tap to manage"
                        },
                        badgeText = if (blockedCount > 0) blockedCount.toString() else null,
                        badgeContainerColor = Color(0xFFFF646E).copy(alpha = 0.16f),
                        badgeContentColor = Color(0xFFFF646E),
                        onClick = { showBlockedUsersSheet = true },
                        modifier = Modifier.testTag("profile_blocked_users_row")
                    )

                    if (SuperAdminIdentity.isSuperAdminUser(userProfile)) {
                        InsetHairlineDivider()
                        SettingsActionRow(
                            icon = Icons.Rounded.VerifiedUser,
                            iconTint = colors.accentGold,
                            title = stringResource(R.string.profile_admin_card_title),
                            subtitle = if (isAdminModeActive) {
                                stringResource(R.string.profile_admin_card_sub_on)
                            } else {
                                stringResource(R.string.profile_admin_card_sub_off)
                            },
                            badgeText = if (isAdminModeActive) "ON" else "OFF",
                            badgeAccent = isAdminModeActive,
                            onClick = onOpenAdminPanel,
                            modifier = Modifier.testTag("profile_admin_panel_card")
                        )
                    }

                    InsetHairlineDivider()

                    // Private Contact Summary (owner-only)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("profile_private_details_card"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Private Account Info",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = colors.surfaceElevated
                            ) {
                                Text(
                                    text = stringResource(R.string.profile_private_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }

                        PrivateDetailRow(
                            icon = Icons.Rounded.Email,
                            label = "Email",
                            value = resolvedContactEmail.ifBlank { "Not added yet" }
                        )
                        PrivateDetailRow(
                            icon = Icons.Rounded.Phone,
                            label = stringResource(R.string.profile_phone_label),
                            value = resolvedPhone.ifBlank { "Not added yet" }
                        )
                        if (resolvedCity.isNotBlank()) {
                            PrivateDetailRow(
                                icon = Icons.Rounded.LocationCity,
                                label = "City",
                                value = resolvedCity
                            )
                        }
                        if (resolvedDob.isNotBlank()) {
                            PrivateDetailRow(
                                icon = Icons.Rounded.Cake,
                                label = "Date of Birth",
                                value = resolvedDob
                            )
                        }
                        if (resolvedGender.isNotBlank()) {
                            PrivateDetailRow(
                                icon = Icons.Rounded.AutoAwesome,
                                label = "Gender",
                                value = resolvedGender
                            )
                        }
                        if (privateDetails != null && privateDetails.deviceModel.isNotBlank()) {
                            PrivateDetailRow(
                                icon = Icons.Rounded.Devices,
                                label = stringResource(R.string.profile_device_section_title),
                                value = "${privateDetails.deviceManufacturer} ${privateDetails.deviceModel} • Android ${privateDetails.androidVersion} (${recentSessions.size.coerceAtLeast(1)} recent)"
                            )
                        }
                    }
                }
            }

            // 6.5 Inset Grouped Settings Block: Privacy & Discovery
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Privacy")
                MorganTonalCard(
                    containerColor = colors.surface,
                    cornerRadius = 20.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_privacy_settings_card")
                ) {
                    val showInWorldEnabled = userProfile?.showInWorld ?: true
                    SettingsSwitchRow(
                        icon = Icons.Rounded.Public,
                        iconTint = colors.primary,
                        title = "Show profile in World",
                        subtitle = "Allow other users to discover you in the World tab",
                        checked = showInWorldEnabled,
                        onCheckedChange = { enabled ->
                            FeedbackManager.playUiSelect()
                            onToggleShowInWorld(enabled)
                        },
                        switchTag = "profile_show_in_world_switch"
                    )
                }
            }

            // 7. Inset Grouped Settings Block: Sound & Haptics
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Sound & Haptics")
                MorganTonalCard(
                    containerColor = colors.surface,
                    cornerRadius = 20.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_feedback_settings_card")
                ) {
                    SettingsSwitchRow(
                        icon = if (soundEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        iconTint = colors.primary,
                        title = "Sound Effects",
                        subtitle = "Ludo dice, hops, captures & chat chimes",
                        checked = soundEnabled,
                        onCheckedChange = { enabled ->
                            FeedbackManager.setSoundEnabled(enabled)
                            if (enabled) FeedbackManager.playUiSelect()
                        },
                        switchTag = "profile_sound_switch"
                    )
                    InsetHairlineDivider()
                    SettingsSwitchRow(
                        icon = Icons.Rounded.Vibration,
                        iconTint = colors.secondary,
                        title = "Haptic Feedback",
                        subtitle = "Tactile vibration pulses across game & UI",
                        checked = hapticsEnabled,
                        onCheckedChange = { enabled ->
                            FeedbackManager.setHapticsEnabled(enabled)
                            if (enabled) FeedbackManager.playUiHapticOnly()
                        },
                        switchTag = "profile_haptics_switch"
                    )
                }

                SettingsDisclosureRow(
                    title = "Advanced sound & touch",
                    subtitle = "Levels, previews, haptic strength & motion",
                    expanded = showFeedbackDetails,
                    onClick = { showFeedbackDetails = !showFeedbackDetails },
                    tag = "profile_feedback_details_disclosure"
                )
                if (showFeedbackDetails) FeedbackSettingsSection()
            }

            SettingsDisclosureRow(
                title = "Advanced",
                subtitle = "Diagnostics and maintenance tools",
                expanded = showAdvanced,
                onClick = { showAdvanced = !showAdvanced },
                tag = "profile_advanced_disclosure"
            )
            if (showAdvanced) {
                // 8. Inset Grouped Settings Block: Notifications, Push Health & System
                var showStartupPermissionsSheet by remember { mutableStateOf(false) }
                val resolvedUid = userProfile?.uid?.ifBlank { userProfile.id }.orEmpty()
                    .ifBlank { com.example.data.PushDiagnosticsStore.resolveCurrentUid(context).orEmpty() }
                val resolvedName = userProfile?.displayName?.ifBlank { userProfile.username }.orEmpty()

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingsDisclosureRow(
                        title = "Push diagnostics",
                        subtitle = "Notification delivery and startup permissions",
                        expanded = showPushDetails,
                        onClick = { showPushDetails = !showPushDetails },
                        tag = "profile_push_diagnostics_disclosure"
                    )
                    if (showPushDetails) com.example.ui.components.PushDiagnosticsCard(
                        uid = resolvedUid,
                        displayName = resolvedName,
                        onOpenStartupPermissions = { showStartupPermissionsSheet = true },
                        onFeedback = { msg ->
                            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                        }
                    )
                }

                if (showStartupPermissionsSheet) {
                    com.example.ui.components.StartupPermissionsSheet(
                        onDismiss = { showStartupPermissionsSheet = false },
                        onMaybeLater = { showStartupPermissionsSheet = false }
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionLabel("System")
                    MorganTonalCard(
                        containerColor = colors.surface,
                        cornerRadius = 20.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SettingsDisclosureRow(
                            title = "Storage & maintenance",
                            subtitle = "Offline cache and connection check",
                            expanded = showSystemTools,
                            onClick = { showSystemTools = !showSystemTools },
                            tag = "profile_system_tools_disclosure"
                        )
                        if (showSystemTools) {
                        val cacheScope = rememberCoroutineScope()
                        var localOfflineCacheBytes by remember { mutableLongStateOf(-1L) }
                        var localIsClearingCache by remember { mutableStateOf(false) }
                        if (hoistedOfflineCacheBytes == null) {
                            LaunchedEffect(Unit) {
                                localOfflineCacheBytes = com.example.data.AssetVaultManager.computeOfflineStorageBytes(context)
                            }
                        }
                        val effectiveCacheBytes = hoistedOfflineCacheBytes ?: localOfflineCacheBytes
                        val effectiveClearing = if (onClearOfflineTempCaches != null) {
                            isClearingOfflineCache
                        } else {
                            localIsClearingCache
                        }
                        val formattedCacheLabel = remember(effectiveCacheBytes, effectiveClearing) {
                            when {
                                effectiveClearing -> "Clearing temporary media & video cache…"
                                effectiveCacheBytes < 0L -> "Calculating offline media & assets…"
                                else -> "Offline media & assets: ${com.example.data.ChatSchemaConstants.formatFileSize(effectiveCacheBytes)}"
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 13.dp)
                                .testTag("profile_offline_storage_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SettingsSquircleIcon(
                                icon = Icons.Rounded.Storage,
                                tint = colors.accentGold
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Offline Storage & Cache",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = formattedCacheLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                onClick = {
                                    if (!effectiveClearing) {
                                        FeedbackManager.playUiTap()
                                        if (onClearOfflineTempCaches != null) {
                                            onClearOfflineTempCaches()
                                        } else {
                                            localIsClearingCache = true
                                            cacheScope.launch {
                                                localOfflineCacheBytes = com.example.data.AssetVaultManager.clearTempCaches(context)
                                                localIsClearingCache = false
                                            }
                                        }
                                    }
                                },
                                enabled = !effectiveClearing,
                                shape = CircleShape,
                                color = colors.surfaceElevated,
                                border = BorderStroke(1.dp, colors.hairline),
                                modifier = Modifier.testTag("profile_clear_temp_cache_button")
                            ) {
                                Text(
                                    text = if (effectiveClearing) "Clearing…" else "Clear Media Cache",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                )
                            }
                        }
                        InsetHairlineDivider()
                        SettingsActionRow(
                            icon = Icons.Rounded.NetworkCheck,
                            iconTint = colors.secondary,
                            title = stringResource(R.string.diag_button_label),
                            subtitle = "Verify Firestore, Realtime DB, Voice & Storage",
                            onClick = { showDiagnostics = true },
                            modifier = Modifier.testTag("profile_connection_check_button")
                        )
                        InsetHairlineDivider()
                        }
                    }
                }
            }

            MorganTonalCard(
                containerColor = colors.surface,
                cornerRadius = 20.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                SettingsActionRow(
                    icon = Icons.AutoMirrored.Rounded.Logout,
                    iconTint = colors.danger,
                    title = stringResource(R.string.profile_sign_out),
                    subtitle = "Sign out of $handle on this device",
                    titleColor = colors.danger,
                    onClick = onSignOut,
                    modifier = Modifier.testTag("magazine_sign_out_button")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MorganLogoBadge(size = 20.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Morgan v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
            }
            }
                }
            }
        }

        selectedReviewMatch?.let { reviewMatch ->
            com.example.chess.ChessPostMatchScreen(
                match = reviewMatch,
                onDismiss = { selectedReviewMatch = null },
                onPlayChess = onOpenChessHub
            )
        }

        if (showDiagnostics) {
            ConnectionDiagnosticsDialog(onDismiss = { showDiagnostics = false })
        }
        if (showAccountSetupDialog) {
            AccountSetupDialog(
                initialDisplayName = userProfile?.displayName.orEmpty(),
                initialContactEmail = resolvedContactEmail,
                initialPhoneNumber = resolvedPhone,
                initialDateOfBirth = resolvedDob,
                initialGender = resolvedGender,
                initialCity = resolvedCity,
                initialBio = userProfile?.bio.orEmpty(),
                isSaving = isSavingAccountSetup,
                serverError = accountSetupError,
                onClearError = onClearAccountSetupError,
                onDismiss = {
                    if (!isSavingAccountSetup) {
                        onClearAccountSetupError()
                        showAccountSetupDialog = false
                    }
                },
                onSave = { name, email, phone, dob, gender, city, bioText ->
                    onSaveAccountSetupDetails(name, email, phone, dob, gender, city, bioText) {
                        showAccountSetupDialog = false
                    }
                }
            )
        }
        if (showUpdatePasswordDialog) {
            UpdatePasswordDialog(
                isSaving = isUpdatingPassword,
                serverError = passwordUpdateError,
                onClearError = onClearPasswordUpdateError,
                onDismiss = {
                    if (!isUpdatingPassword) {
                        onClearPasswordUpdateError()
                        showUpdatePasswordDialog = false
                    }
                },
                onSave = { currentPwd, newPwd, confirmPwd ->
                    onUpdatePassword(currentPwd, newPwd, confirmPwd) {
                        showUpdatePasswordDialog = false
                    }
                }
            )
        }
        if (showBlockedUsersSheet) {
            ModalBottomSheet(
                onDismissRequest = { showBlockedUsersSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = colors.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .navigationBarsPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 28.dp)
                        .testTag("blocked_users_sheet"),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Blocked Users (${blockedUsers.size})",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.textPrimary
                        )
                        IconButton(onClick = { showBlockedUsersSheet = false }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = colors.textSecondary
                            )
                        }
                    }

                    if (blockedUsers.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = colors.surfaceElevated,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Block,
                                    contentDescription = null,
                                    tint = colors.textSecondary.copy(alpha = 0.6f),
                                    modifier = Modifier.size(28.dp)
                                )
                                Text(
                                    text = "No blocked users",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "Anyone you block from a contact profile will appear here so you can unblock them anytime.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            blockedUsers.forEach { blocked ->
                                val bName = blocked.displayName.ifBlank { blocked.username.ifBlank { "Morgan User" } }
                                val bHandle = blocked.username.trim().removePrefix("@").takeIf { it.isNotBlank() }?.let { "@$it" }.orEmpty()
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = colors.surfaceElevated,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        MorganSquircleAvatar(
                                            name = bName,
                                            photoUrl = blocked.photoURL,
                                            size = 42.dp,
                                            seed = blocked.uid.ifBlank { bName }
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                        ) {
                                            Text(
                                                text = bName,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (bHandle.isNotBlank()) {
                                                Text(
                                                    text = bHandle,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.textSecondary,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                        Button(
                                            onClick = {
                                                FeedbackManager.playUiTap()
                                                onUnblockUser(blocked)
                                            },
                                            shape = CircleShape,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = colors.primary,
                                                contentColor = colors.onPrimary
                                            ),
                                            modifier = Modifier.testTag("unblock_user_${blocked.uid}")
                                        ) {
                                            Text(
                                                text = "Unblock",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        ),
        color = MorganTheme.colors.textSecondary,
        modifier = Modifier.padding(start = 6.dp)
    )
}

@Composable
private fun InsetHairlineDivider() {
    HorizontalDivider(
        color = MorganTheme.colors.hairline,
        thickness = 0.6.dp,
        modifier = Modifier.padding(start = 62.dp, end = 16.dp)
    )
}

@Composable
private fun SettingsSquircleIcon(
    icon: ImageVector,
    tint: Color
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(tint.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun ProfileMetricTile(
    value: String,
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    MorganTonalCard(
        containerColor = colors.surface,
        cornerRadius = 18.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 15.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold
                ).withTabularDigits(),
                color = accentColor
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
}

@Composable
private fun AppearancePillCard(
    title: String,
    subtitle: String,
    swatchBg: Color,
    swatchAccent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (selected) colors.primaryContainer else colors.surface,
        border = if (selected) BorderStroke(1.5.dp, colors.primary) else null,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(swatchBg)
                            .border(1.5.dp, colors.hairline, CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(swatchAccent)
                            .border(1.5.dp, colors.surface, CircleShape)
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Active theme",
                        tint = colors.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    titleColor: Color = MorganTheme.colors.textPrimary,
    badgeText: String? = null,
    badgeAccent: Boolean = false,
    badgeContainerColor: Color? = null,
    badgeContentColor: Color? = null
) {
    val colors = MorganTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable {
                FeedbackManager.playUiTap()
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsSquircleIcon(icon = icon, tint = iconTint)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = titleColor
                )
                if (!badgeText.isNullOrBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = badgeContainerColor ?: if (badgeAccent) colors.primaryContainer else colors.surfaceElevated
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = badgeContentColor ?: if (badgeAccent) colors.primary else colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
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
            tint = colors.textSecondary.copy(alpha = 0.7f),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun SettingsDisclosureRow(
    title: String,
    subtitle: String,
    expanded: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    val colors = MorganTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = colors.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text(
            text = if (expanded) "Hide" else "Show",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.primary
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTag: String
) {
    val colors = MorganTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsSquircleIcon(icon = icon, tint = iconTint)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onPrimary,
                checkedTrackColor = colors.primary,
                uncheckedThumbColor = colors.textSecondary,
                uncheckedTrackColor = colors.surfaceElevated,
                uncheckedBorderColor = Color.Transparent
            ),
            modifier = Modifier.testTag(switchTag)
        )
    }
}

@Composable
private fun PrivateDetailRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    val colors = MorganTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(16.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun UpdatePasswordDialog(
    isSaving: Boolean,
    serverError: String?,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (currentPassword: String, newPassword: String, confirmNewPassword: String) -> Unit
) {
    val colors = MorganTheme.colors
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPasswords by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val displayedError = localError ?: serverError
    val transformation = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = colors.surface,
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
                .imePadding()
                .testTag("update_password_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        SettingsSquircleIcon(icon = Icons.Rounded.Key, tint = colors.primary)
                        Column {
                            Text(
                                text = "Update Password",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Re-authenticates and syncs your new password.",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { showPasswords = !showPasswords },
                            enabled = !isSaving
                        ) {
                            Icon(
                                imageVector = if (showPasswords) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle password visibility",
                                tint = colors.textSecondary
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            enabled = !isSaving,
                            modifier = Modifier.testTag("update_password_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.close_desc),
                                tint = colors.textSecondary
                            )
                        }
                    }
                }

                MorganTonalTextField(
                    value = currentPassword,
                    onValueChange = {
                        currentPassword = it
                        localError = null
                        onClearError()
                    },
                    label = "Current Password",
                    placeholder = "Enter current password",
                    enabled = !isSaving,
                    visualTransformation = transformation,
                    modifier = Modifier.testTag("profile_current_password_input")
                )

                MorganTonalTextField(
                    value = newPassword,
                    onValueChange = {
                        newPassword = it
                        localError = null
                        onClearError()
                    },
                    label = "New Password (min ${ChatSchemaConstants.MIN_PASSWORD_LENGTH} chars)",
                    placeholder = "Enter new password",
                    enabled = !isSaving,
                    visualTransformation = transformation,
                    modifier = Modifier.testTag("profile_new_password_input")
                )

                MorganTonalTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        localError = null
                        onClearError()
                    },
                    label = "Confirm New Password",
                    placeholder = "Re-enter new password",
                    enabled = !isSaving,
                    visualTransformation = transformation,
                    modifier = Modifier.testTag("profile_confirm_password_input")
                )

                if (!displayedError.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.dangerContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = displayedError,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isSaving,
                        modifier = Modifier.testTag("update_password_cancel_button")
                    ) {
                        Text("Cancel", color = colors.textSecondary)
                    }
                    MorganPillButton(
                        text = if (isSaving) "Updating…" else "Update Password",
                        onClick = {
                            when {
                                currentPassword.isEmpty() ->
                                    localError = "Enter your current password."
                                newPassword.length < ChatSchemaConstants.MIN_PASSWORD_LENGTH ->
                                    localError = "New password must be at least ${ChatSchemaConstants.MIN_PASSWORD_LENGTH} characters."
                                newPassword != confirmPassword ->
                                    localError = "New password and confirmation do not match."
                                newPassword == currentPassword ->
                                    localError = "Choose a new password different from your current password."
                                else -> {
                                    localError = null
                                    onSave(currentPassword, newPassword, confirmPassword)
                                }
                            }
                        },
                        isLoading = isSaving,
                        enabled = !isSaving,
                        height = 46.dp,
                        modifier = Modifier.testTag("update_password_save_button")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountSetupDialog(
    initialDisplayName: String,
    initialContactEmail: String,
    initialPhoneNumber: String,
    initialDateOfBirth: String,
    initialGender: String,
    initialCity: String,
    initialBio: String,
    isSaving: Boolean,
    serverError: String?,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (
        displayName: String,
        contactEmail: String,
        phoneNumber: String,
        dateOfBirth: String,
        gender: String,
        city: String,
        bio: String
    ) -> Unit
) {
    val context = LocalContext.current
    val colors = MorganTheme.colors

    var displayName by remember { mutableStateOf(initialDisplayName) }
    var contactEmail by remember { mutableStateOf(initialContactEmail) }
    var phoneNumber by remember { mutableStateOf(initialPhoneNumber) }
    var dateOfBirth by remember { mutableStateOf(initialDateOfBirth) }
    var gender by remember { mutableStateOf(initialGender) }
    var city by remember { mutableStateOf(initialCity) }
    var bio by remember { mutableStateOf(initialBio) }
    var localError by remember { mutableStateOf<String?>(null) }

    val genderOptions = remember { listOf("Male", "Female", "Other", "Prefer not to say") }
    val displayedError = localError ?: serverError

    fun openDatePicker() {
        val cal = Calendar.getInstance()
        val parts = dateOfBirth.split("/", "-")
        val initYear = parts.getOrNull(2)?.toIntOrNull()
            ?: parts.getOrNull(0)?.takeIf { it.length == 4 }?.toIntOrNull()
            ?: 2000
        val initMonth = ((parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1).coerceIn(0, 11)
        val initDay = (parts.getOrNull(0)?.takeIf { it.length <= 2 }?.toIntOrNull()
            ?: parts.getOrNull(2)?.takeIf { it.length <= 2 }?.toIntOrNull()
            ?: 1).coerceIn(1, 31)
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                dateOfBirth = String.format(Locale.US, "%02d/%02d/%04d", dayOfMonth, month + 1, year)
                localError = null
                onClearError()
            },
            initYear.coerceIn(1920, cal.get(Calendar.YEAR)),
            initMonth,
            initDay
        ).show()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = colors.surface,
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
                .imePadding()
                .testTag("account_setup_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        SettingsSquircleIcon(icon = Icons.Rounded.Badge, tint = colors.primary)
                        Column {
                            Text(
                                text = "Set Up Account",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Saved directly to Morgan — no OTP needed.",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isSaving,
                        modifier = Modifier.testTag("account_setup_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.close_desc),
                            tint = colors.textSecondary
                        )
                    }
                }

                MorganTonalTextField(
                    value = contactEmail,
                    onValueChange = {
                        contactEmail = it.take(120)
                        localError = null
                        onClearError()
                    },
                    label = "Email Address",
                    placeholder = "you@example.com",
                    leadingIcon = Icons.Rounded.Email,
                    enabled = !isSaving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.testTag("account_setup_email_input")
                )

                MorganTonalTextField(
                    value = phoneNumber,
                    onValueChange = {
                        phoneNumber = it.take(30)
                        localError = null
                        onClearError()
                    },
                    label = "Phone Number",
                    placeholder = "+91 98765 43210",
                    leadingIcon = Icons.Rounded.Phone,
                    enabled = !isSaving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.testTag("account_setup_phone_input")
                )

                MorganTonalTextField(
                    value = dateOfBirth,
                    onValueChange = {
                        dateOfBirth = it.take(24)
                        localError = null
                        onClearError()
                    },
                    label = "Date of Birth (DD/MM/YYYY)",
                    placeholder = "15/08/2000",
                    leadingIcon = Icons.Rounded.Cake,
                    trailingContent = {
                        IconButton(
                            onClick = { openDatePicker() },
                            enabled = !isSaving
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = "Pick date of birth",
                                tint = colors.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    enabled = !isSaving,
                    modifier = Modifier.testTag("account_setup_dob_input")
                )

                MorganTonalTextField(
                    value = displayName,
                    onValueChange = {
                        displayName = it.take(ChatSchemaConstants.MAX_DISPLAY_NAME_LENGTH)
                        localError = null
                        onClearError()
                    },
                    label = "Display Name",
                    placeholder = "How friends see your name",
                    leadingIcon = Icons.Rounded.Badge,
                    enabled = !isSaving,
                    modifier = Modifier.testTag("account_setup_displayname_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Gender",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        genderOptions.forEach { option ->
                            val selected = gender.equals(option, ignoreCase = true)
                            Surface(
                                onClick = {
                                    if (!isSaving) {
                                        FeedbackManager.playUiTap()
                                        gender = if (selected) "" else option
                                    }
                                },
                                shape = CircleShape,
                                color = if (selected) colors.primary else colors.surfaceElevated
                            ) {
                                Text(
                                    text = option,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) colors.onPrimary else colors.textPrimary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }

                MorganTonalTextField(
                    value = city,
                    onValueChange = {
                        city = it.take(80)
                        localError = null
                        onClearError()
                    },
                    label = "City / Location",
                    placeholder = "e.g. Mumbai, Delhi, London",
                    leadingIcon = Icons.Rounded.LocationCity,
                    enabled = !isSaving,
                    modifier = Modifier.testTag("account_setup_city_input")
                )

                MorganTonalTextField(
                    value = bio,
                    onValueChange = {
                        bio = it.take(ChatSchemaConstants.MAX_BIO_LENGTH)
                        localError = null
                        onClearError()
                    },
                    label = "Short Bio",
                    placeholder = "Tell people a bit about yourself",
                    singleLine = false,
                    maxLines = 4,
                    enabled = !isSaving,
                    modifier = Modifier.testTag("account_setup_bio_input")
                )

                if (!displayedError.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.dangerContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = displayedError,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isSaving,
                        modifier = Modifier.testTag("account_setup_cancel_button")
                    ) {
                        Text("Cancel", color = colors.textSecondary)
                    }
                    MorganPillButton(
                        text = if (isSaving) "Saving…" else "Save Details",
                        onClick = {
                            val cleanEmail = contactEmail.trim()
                            if (cleanEmail.isNotBlank() && (!cleanEmail.contains("@") || !cleanEmail.contains("."))) {
                                localError = "Enter a valid email address or leave it blank."
                                return@MorganPillButton
                            }
                            localError = null
                            onSave(
                                displayName.trim(),
                                cleanEmail,
                                phoneNumber.trim(),
                                dateOfBirth.trim(),
                                gender.trim(),
                                city.trim(),
                                bio.trim()
                            )
                        },
                        isLoading = isSaving,
                        enabled = !isSaving,
                        height = 46.dp,
                        modifier = Modifier.testTag("account_setup_save_button")
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderArtworkChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = MorganTheme.colors
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) colors.primary else colors.surfaceElevated,
        border = if (selected) null else BorderStroke(1.dp, colors.hairline),
        modifier = Modifier.testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) colors.onPrimary else colors.textPrimary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        )
    }
}

