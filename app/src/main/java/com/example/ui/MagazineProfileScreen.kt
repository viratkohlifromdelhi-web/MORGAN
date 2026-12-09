package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.admin.SuperAdminIdentity
import com.example.data.AuthIdentityHelper
import com.example.data.ChatRoom
import com.example.data.ChatSchemaConstants
import com.example.data.FirebaseProvider
import com.example.data.ThemeMode
import com.example.data.ThemeSettings
import com.example.data.UserPrivateDetails
import com.example.data.UserProfile
import com.example.data.UserSessionLog
import com.example.ui.components.ConnectionDiagnosticsDialog
import com.example.ui.components.GradientActionButton
import com.example.ui.theme.CandyAcidLime
import com.example.ui.theme.CandyInk
import com.example.ui.theme.CandyOrange
import com.example.ui.theme.MorganThemeDefaults
import com.example.ui.theme.NoirCard
import com.example.ui.theme.NoirGradientAmber
import com.example.ui.theme.NoirGradientPurple
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.GoogleAuthProvider

@OptIn(ExperimentalLayoutApi::class)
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
    onSignOut: () -> Unit,
    isAdminModeActive: Boolean = false,
    onOpenAdminPanel: () -> Unit = {},
    isSavingGoogleAccountSetup: Boolean = false,
    googleAccountSetupError: String? = null,
    onClearGoogleAccountSetupError: () -> Unit = {},
    onUpdateGoogleAccountAndSetPassword: (
        newPassword: String,
        confirmPassword: String,
        username: String,
        dateOfBirth: String,
        onSuccess: () -> Unit
    ) -> Unit = { _, _, _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val bgColor = MaterialTheme.colorScheme.background
    var showDiagnostics by remember { mutableStateOf(false) }
    var showGoogleAccountSetupDialog by remember { mutableStateOf(false) }
    var passwordLinkedThisSession by remember(userProfile?.uid) { mutableStateOf(false) }

    val authUser = FirebaseProvider.getAuth().getOrNull()?.currentUser
    val isGoogleSignedIn = authUser?.providerData?.any {
        it.providerId == GoogleAuthProvider.PROVIDER_ID
    } == true
    val hasPasswordProvider = passwordLinkedThisSession || (authUser?.providerData?.any {
        it.providerId == EmailAuthProvider.PROVIDER_ID
    } == true)

    val displayName = userProfile?.displayName?.ifBlank { "Morgan User" } ?: "Morgan User"
    val handle = userProfile?.handleLabel ?: "@morgan"
    val statusMsg = userProfile?.statusMessage.orEmpty()
    val bio = userProfile?.bio?.takeIf { it.isNotBlank() }
        ?: "Creating real-time moments, voice notes, and late-night threads."
    val interests = userProfile?.interests?.takeIf { it.isNotEmpty() }
        ?: ChatWorkspaceViewModel.DEFAULT_PROFILE_INTERESTS
    val totalChats = chats.size
    val totalMessages = userProfile?.totalMessagesSent ?: 0
    val loginCount = privateDetails?.loginCount?.coerceAtLeast(1) ?: 1

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) onUploadAvatar(uri)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor),
        contentAlignment = Alignment.TopCenter
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 120.dp)
            .testTag("magazine_profile_screen")
    ) {
        // 1. Edge-to-Edge Editorial Portrait Hero fading into background
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(296.dp)
        ) {
            if (!userProfile?.photoURL.isNullOrBlank()) {
                AsyncImage(
                    model = userProfile?.photoURL,
                    contentDescription = "$displayName portrait",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = if (chatColors.isNoirDark) {
                                    listOf(Color(0xFF28193D), Color(0xFF1A1A24), Color(0xFF3E1C1A))
                                } else {
                                    listOf(chatColors.pastelFolders[4], chatColors.pastelFolders[1], chatColors.pastelFolders[2])
                                }
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = ChatSchemaConstants.initialsFor(displayName),
                        style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Black),
                        color = if (chatColors.isNoirDark) Color.White.copy(alpha = 0.85f) else CandyInk.copy(alpha = 0.78f)
                    )
                }
            }

            // Smooth vertical scrim fading hero directly into screen canvas
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.25f),
                            0.52f to Color.Transparent,
                            0.82f to bgColor.copy(alpha = 0.88f),
                            1.0f to bgColor
                        )
                    )
            )

            // Top-right row: Upload Avatar button + Online pill
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = {
                        if (!isUploadingAvatar) {
                            avatarPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    },
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.56f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    modifier = Modifier.testTag("profile_upload_avatar_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isUploadingAvatar) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AddAPhoto,
                                contentDescription = stringResource(R.string.profile_upload_avatar_desc),
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = if (isUploadingAvatar) "Uploading…" else "Photo",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.56f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(CandyAcidLime)
                        )
                        Text(
                            text = stringResource(R.string.profile_status_online).lowercase(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                }
            }

            // Bold Magazine Name, @username & status anchored at bottom seam
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 22.dp, vertical = 10.dp)
            ) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = handle,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = chatColors.displayAccent
                    )
                    if (statusMsg.isNotBlank()) {
                        Text(
                            text = "• $statusMsg",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
        ) {
            Spacer(modifier = Modifier.height(14.dp))

            // 2. Editorial 3-Column Stats Row
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProfileStatItem(
                        value = totalChats.toString(),
                        label = stringResource(R.string.profile_stats_chats),
                        modifier = Modifier.weight(1f)
                    )
                    VerticalDivider(
                        modifier = Modifier.height(30.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    ProfileStatItem(
                        value = totalMessages.toString(),
                        label = "Messages",
                        modifier = Modifier.weight(1f)
                    )
                    VerticalDivider(
                        modifier = Modifier.height(30.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    ProfileStatItem(
                        value = loginCount.toString(),
                        label = "Sign-ins",
                        accent = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // 3. Bold Quote-Style Bio
            Text(
                text = "“$bio”",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic
                ),
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(modifier = Modifier.height(18.dp))

            // 4. Playful Angled Hashtag Interest Pills
            Text(
                text = stringResource(R.string.profile_interests_label).uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))

            val tilts = listOf(-2.5f, 2.0f, -1.5f, 2.8f, -2.0f, 1.5f)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                interests.forEachIndexed { idx, tag ->
                    val pastelColor = chatColors.pastelFolders[idx % chatColors.pastelFolders.size]
                    val tilt = if (chatColors.isNoirDark) 0f else tilts[idx % tilts.size]
                    Surface(
                        shape = CircleShape,
                        color = if (chatColors.isNoirDark) NoirCard else pastelColor,
                        border = BorderStroke(
                            1.dp,
                            if (chatColors.isNoirDark) Color.White.copy(alpha = 0.14f) else CandyInk.copy(alpha = 0.12f)
                        ),
                        modifier = Modifier
                            .rotate(tilt)
                            .clip(CircleShape)
                            .clickable(onClick = onEditProfile)
                    ) {
                        Text(
                            text = if (tag.startsWith("#")) tag else "#$tag",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (chatColors.isNoirDark) Color.White else CandyInk,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // 5. Strictly Owner-Only Private Contact & Optional Gmail Verification Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_private_details_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = chatColors.displayAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.profile_private_section_title).uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = stringResource(R.string.profile_private_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    PrivateDetailRow(
                        icon = Icons.Rounded.Phone,
                        label = stringResource(R.string.profile_phone_label),
                        value = privateDetails?.phoneNumber?.ifBlank { "Not added" } ?: "Not added"
                    )

                    // Gmail row with subtle Verified / Unverified pill
                    val savedGmail = privateDetails?.gmail.orEmpty()
                    val isGmailVerified = privateDetails?.emailVerified == true
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Email,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.profile_gmail_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = savedGmail.ifBlank { "Not added" },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (savedGmail.isNotBlank()) {
                            Surface(
                                shape = CircleShape,
                                color = if (isGmailVerified) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                modifier = Modifier.testTag("profile_gmail_status_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (isGmailVerified) {
                                        Icon(
                                            imageVector = Icons.Rounded.Verified,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = if (isGmailVerified) {
                                            stringResource(R.string.profile_gmail_verified)
                                        } else {
                                            stringResource(R.string.profile_gmail_unverified)
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (isGmailVerified) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Optional Gmail Verification controls (shown only when Gmail is saved and not yet verified)
                    if (savedGmail.isNotBlank() && !isGmailVerified) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.profile_verify_gmail_note),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = onVerifyGmail,
                                    enabled = !isVerifyingGmail,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("profile_verify_gmail_button")
                                ) {
                                    if (isVerifyingGmail) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.MarkEmailRead,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.profile_verify_gmail_cta),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = onCheckGmailStatus,
                                    enabled = !isVerifyingGmail,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("profile_check_gmail_status_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.profile_check_status_cta),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }

                    val personalExtras = listOfNotNull(
                        privateDetails?.city?.takeIf { it.isNotBlank() }?.let { Icons.Rounded.LocationCity to it },
                        privateDetails?.dateOfBirth?.takeIf { it.isNotBlank() }?.let { Icons.Rounded.Cake to it }
                    )
                    if (personalExtras.isNotEmpty() || !privateDetails?.gender.isNullOrBlank()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        personalExtras.forEach { (icon, value) ->
                            PrivateDetailRow(
                                icon = icon,
                                label = if (icon == Icons.Rounded.LocationCity) "City" else "Birthday",
                                value = value
                            )
                        }
                        if (!privateDetails?.gender.isNullOrBlank()) {
                            PrivateDetailRow(
                                icon = Icons.Rounded.AutoAwesome,
                                label = "Gender",
                                value = privateDetails?.gender.orEmpty()
                            )
                        }
                    }

                    // Device & Session summary
                    if (privateDetails != null && privateDetails.deviceModel.isNotBlank()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        PrivateDetailRow(
                            icon = Icons.Rounded.Devices,
                            label = stringResource(R.string.profile_device_section_title),
                            value = "${privateDetails.deviceManufacturer} ${privateDetails.deviceModel} • Android ${privateDetails.androidVersion} (${recentSessions.size.coerceAtLeast(1)} recent)"
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // 5a. Google Sign-In: Update Account & Set Login Password Card
            if (isGoogleSignedIn) {
                Surface(
                    onClick = {
                        onClearGoogleAccountSetupError()
                        showGoogleAccountSetupDialog = true
                    },
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        width = 1.2.dp,
                        color = if (hasPasswordProvider) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        } else {
                            chatColors.displayAccent.copy(alpha = 0.6f)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_google_account_setup_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = chatColors.displayAccent.copy(alpha = 0.16f),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Key,
                                    contentDescription = null,
                                    tint = chatColors.displayAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.profile_google_setup_title),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = if (hasPasswordProvider) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        chatColors.displayAccent.copy(alpha = 0.2f)
                                    }
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (hasPasswordProvider) {
                                                R.string.profile_google_setup_badge_set
                                            } else {
                                                R.string.profile_google_setup_badge_unset
                                            }
                                        ),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (hasPasswordProvider) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            chatColors.displayAccent
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(
                                    if (hasPasswordProvider) {
                                        R.string.profile_google_setup_sub_set
                                    } else {
                                        R.string.profile_google_setup_sub_unset
                                    }
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))
            }

            // 5b. Admin Panel Entry Card — strictly rendered ONLY for Super Admin / admins
            if (SuperAdminIdentity.isSuperAdmin(userProfile)) {
                Surface(
                    onClick = onOpenAdminPanel,
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        width = if (isAdminModeActive) 1.6.dp else 1.dp,
                        color = if (isAdminModeActive) NoirGradientAmber else NoirGradientPurple.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_admin_panel_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        NoirGradientPurple.copy(alpha = 0.16f),
                                        NoirGradientAmber.copy(alpha = 0.10f)
                                    )
                                )
                            )
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = NoirGradientPurple.copy(alpha = 0.22f),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    tint = NoirGradientAmber,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.profile_admin_card_title),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = if (isAdminModeActive) {
                                        NoirGradientAmber.copy(alpha = 0.24f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    }
                                ) {
                                    Text(
                                        text = if (isAdminModeActive) "ON" else "OFF",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                        color = if (isAdminModeActive) NoirGradientAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (isAdminModeActive) {
                                    stringResource(R.string.profile_admin_card_sub_on)
                                } else {
                                    stringResource(R.string.profile_admin_card_sub_off)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))
            }

            // 6. Dual Signature Theme Switcher (Noir Social <-> Candy Pop)
            Text(
                text = stringResource(R.string.profile_appearance).uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ThemeShowcaseCard(
                    title = stringResource(R.string.theme_noir_label),
                    subtitle = "Editorial dark & glass",
                    isSelected = chatColors.isNoirDark,
                    cardBg = Color(0xFF14141A),
                    titleColor = Color.White,
                    accentColor = NoirGradientAmber,
                    icon = Icons.Outlined.DarkMode,
                    onClick = { onSelectThemeMode(ThemeMode.DARK) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("profile_theme_noir_card")
                )

                ThemeShowcaseCard(
                    title = stringResource(R.string.theme_candy_label),
                    subtitle = "Pastels & lime pop",
                    isSelected = !chatColors.isNoirDark,
                    cardBg = chatColors.pastelFolders[2],
                    titleColor = CandyInk,
                    accentColor = CandyOrange,
                    icon = Icons.Outlined.LightMode,
                    onClick = { onSelectThemeMode(ThemeMode.LIGHT) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("profile_theme_candy_card")
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // 7. Signature Purple-to-Amber Gradient Primary CTA
            GradientActionButton(
                text = stringResource(R.string.profile_edit_cta),
                icon = Icons.Outlined.Edit,
                onClick = onEditProfile,
                modifier = Modifier.testTag("magazine_edit_profile_button")
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = { showDiagnostics = true },
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("profile_connection_check_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.NetworkCheck,
                    contentDescription = null,
                    tint = chatColors.displayAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.diag_button_label),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("magazine_sign_out_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.profile_sign_out),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
    if (showDiagnostics) {
        ConnectionDiagnosticsDialog(onDismiss = { showDiagnostics = false })
    }
    if (showGoogleAccountSetupDialog) {
        GoogleAccountPasswordDialog(
            currentUsername = userProfile?.username.orEmpty(),
            currentDob = privateDetails?.dateOfBirth.orEmpty(),
            googleEmail = authUser?.email.orEmpty(),
            hasExistingPassword = hasPasswordProvider,
            isSaving = isSavingGoogleAccountSetup,
            serverError = googleAccountSetupError,
            onClearError = onClearGoogleAccountSetupError,
            onDismiss = {
                if (!isSavingGoogleAccountSetup) {
                    onClearGoogleAccountSetupError()
                    showGoogleAccountSetupDialog = false
                }
            },
            onSave = { newPassword, confirmPassword, usernameInput, dobInput ->
                onUpdateGoogleAccountAndSetPassword(
                    newPassword,
                    confirmPassword,
                    usernameInput,
                    dobInput
                ) {
                    passwordLinkedThisSession = true
                    showGoogleAccountSetupDialog = false
                }
            }
        )
    }
    }
}

@Composable
private fun GoogleAccountPasswordDialog(
    currentUsername: String,
    currentDob: String,
    googleEmail: String,
    hasExistingPassword: Boolean,
    isSaving: Boolean,
    serverError: String?,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (newPassword: String, confirmPassword: String, username: String, dateOfBirth: String) -> Unit
) {
    val chatColors = MorganThemeDefaults.chatColors
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showNewPassword by remember { mutableStateOf(false) }
    var showConfirmPassword by remember { mutableStateOf(false) }
    var usernameInput by remember { mutableStateOf("") }
    var dobInput by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    val displayedError = localError ?: serverError

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .widthIn(max = 520.dp)
                .imePadding()
                .testTag("google_account_setup_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = chatColors.displayAccent.copy(alpha = 0.16f),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Key,
                                    contentDescription = null,
                                    tint = chatColors.displayAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.profile_google_setup_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (googleEmail.isNotBlank()) {
                                Text(
                                    text = googleEmail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isSaving,
                        modifier = Modifier.testTag("google_setup_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.close_desc),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = if (hasExistingPassword) {
                        "Update your login password, and optionally change your User ID or date of birth. You can keep signing in with either Google or User ID + Password."
                    } else {
                        "Link a password to your Google account so you can log in with either Google Sign-In or User ID + Password on this same account."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // 1. New Password (COMPULSORY, min 6 chars)
                OutlinedTextField(
                    value = newPassword,
                    onValueChange = {
                        newPassword = it
                        localError = null
                        onClearError()
                    },
                    label = { Text(stringResource(R.string.profile_google_setup_new_password)) },
                    placeholder = { Text(stringResource(R.string.auth_password_min_hint)) },
                    singleLine = true,
                    enabled = !isSaving,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        IconButton(onClick = { showNewPassword = !showNewPassword }) {
                            Icon(
                                imageVector = if (showNewPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = stringResource(R.string.auth_toggle_password_desc)
                            )
                        }
                    },
                    visualTransformation = if (showNewPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("google_setup_new_password_input")
                )

                // 1b. Confirm Password (COMPULSORY)
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        localError = null
                        onClearError()
                    },
                    label = { Text(stringResource(R.string.profile_google_setup_confirm_password)) },
                    placeholder = { Text("Re-enter new password") },
                    singleLine = true,
                    enabled = !isSaving,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        IconButton(onClick = { showConfirmPassword = !showConfirmPassword }) {
                            Icon(
                                imageVector = if (showConfirmPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = stringResource(R.string.auth_toggle_password_desc)
                            )
                        }
                    },
                    visualTransformation = if (showConfirmPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("google_setup_confirm_password_input")
                )

                // 2. Username / User ID (OPTIONAL)
                OutlinedTextField(
                    value = usernameInput,
                    onValueChange = {
                        usernameInput = it.replace(" ", "").take(21)
                        localError = null
                        onClearError()
                    },
                    label = { Text(stringResource(R.string.profile_google_setup_username_optional)) },
                    placeholder = {
                        Text(
                            if (currentUsername.isNotBlank()) "Current: @$currentUsername (leave blank to keep)"
                            else "e.g. rahul_07"
                        )
                    },
                    supportingText = {
                        Text("Leave blank to keep current User ID. 3–20 lowercase letters, numbers, or _.")
                    },
                    singleLine = true,
                    enabled = !isSaving,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.AlternateEmail,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("google_setup_username_input")
                )

                // 3. Date of Birth (OPTIONAL)
                OutlinedTextField(
                    value = dobInput,
                    onValueChange = {
                        dobInput = it.take(20)
                        localError = null
                        onClearError()
                    },
                    label = { Text(stringResource(R.string.profile_google_setup_dob_optional)) },
                    placeholder = {
                        Text(
                            if (currentDob.isNotBlank()) "Current: $currentDob (leave blank to keep)"
                            else "YYYY-MM-DD (e.g. 1999-08-15)"
                        )
                    },
                    singleLine = true,
                    enabled = !isSaving,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Cake,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("google_setup_dob_input")
                )

                if (!displayedError.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = displayedError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isSaving,
                        modifier = Modifier.testTag("google_setup_cancel_button")
                    ) {
                        Text(stringResource(R.string.profile_reauth_cancel))
                    }
                    Button(
                        onClick = {
                            val trimmedUsername = usernameInput.trim()
                            when {
                                newPassword.length < ChatSchemaConstants.MIN_PASSWORD_LENGTH -> {
                                    localError = "Password must be at least ${ChatSchemaConstants.MIN_PASSWORD_LENGTH} characters."
                                }
                                newPassword != confirmPassword -> {
                                    localError = "Passwords do not match."
                                }
                                trimmedUsername.isNotEmpty() &&
                                    !ChatSchemaConstants.USERNAME_REGEX.matches(
                                        AuthIdentityHelper.normalizeUserId(trimmedUsername)
                                    ) -> {
                                    localError = "User ID must be 3–20 lowercase letters, numbers, or underscores."
                                }
                                else -> {
                                    localError = null
                                    onSave(newPassword, confirmPassword, trimmedUsername, dobInput.trim())
                                }
                            }
                        },
                        enabled = !isSaving && newPassword.isNotEmpty() && confirmPassword.isNotEmpty(),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.testTag("google_setup_save_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.profile_saving))
                        } else {
                            Text(stringResource(R.string.profile_google_setup_save))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivateDetailRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ProfileStatItem(
    value: String,
    label: String,
    accent: Boolean = false,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = if (accent) chatColors.displayAccent else MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ThemeShowcaseCard(
    title: String,
    subtitle: String,
    isSelected: Boolean,
    cardBg: Color,
    titleColor: Color,
    accentColor: Color,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = cardBg,
        border = BorderStroke(
            width = if (isSelected) 2.5.dp else 1.dp,
            color = if (isSelected) NoirGradientPurple else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Active theme",
                        tint = NoirGradientPurple,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = titleColor.copy(alpha = 0.35f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = titleColor
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = titleColor.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
