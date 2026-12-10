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
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.CalendarMonth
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
import androidx.compose.material.icons.rounded.Vibration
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
import androidx.compose.material3.Switch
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.admin.SuperAdminIdentity
import com.example.data.AuthIdentityHelper
import com.example.data.ChatRoom
import com.example.data.ChatSchemaConstants
import com.example.data.FeedbackManager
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
import android.app.DatePickerDialog
import androidx.compose.ui.platform.LocalContext
import java.util.Calendar
import java.util.Locale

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
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val bgColor = MaterialTheme.colorScheme.background
    var showDiagnostics by remember { mutableStateOf(false) }
    var showAccountSetupDialog by remember { mutableStateOf(false) }
    var showUpdatePasswordDialog by remember { mutableStateOf(false) }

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
    val accountSetupCompleted = userProfile?.accountSetupCompleted == true ||
        (resolvedContactEmail.isNotBlank() && resolvedPhone.isNotBlank() && resolvedDob.isNotBlank())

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
                        icon = Icons.Rounded.Email,
                        label = "Email Address",
                        value = resolvedContactEmail.ifBlank { "Not added" }
                    )

                    PrivateDetailRow(
                        icon = Icons.Rounded.Phone,
                        label = stringResource(R.string.profile_phone_label),
                        value = resolvedPhone.ifBlank { "Not added" }
                    )

                    val personalExtras = listOfNotNull(
                        resolvedCity.takeIf { it.isNotBlank() }?.let { Icons.Rounded.LocationCity to it },
                        resolvedDob.takeIf { it.isNotBlank() }?.let { Icons.Rounded.Cake to it }
                    )
                    if (personalExtras.isNotEmpty() || resolvedGender.isNotBlank()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        personalExtras.forEach { (icon, value) ->
                            PrivateDetailRow(
                                icon = icon,
                                label = if (icon == Icons.Rounded.LocationCity) "City" else "Date of Birth",
                                value = value
                            )
                        }
                        if (resolvedGender.isNotBlank()) {
                            PrivateDetailRow(
                                icon = Icons.Rounded.AutoAwesome,
                                label = "Gender",
                                value = resolvedGender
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

            // 5a. Prominent "Set Up Account" Card (shown to all signed-in users, no OTP or Google auth)
            Surface(
                onClick = {
                    onClearAccountSetupError()
                    showAccountSetupDialog = true
                },
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    width = 1.2.dp,
                    color = if (accountSetupCompleted) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    } else {
                        chatColors.displayAccent.copy(alpha = 0.65f)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_account_setup_card")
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
                                imageVector = Icons.Rounded.Badge,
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
                                text = if (accountSetupCompleted) "Edit Account Details" else "Set Up Account",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Surface(
                                shape = CircleShape,
                                color = if (accountSetupCompleted) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    chatColors.displayAccent.copy(alpha = 0.22f)
                                }
                            ) {
                                Text(
                                    text = if (accountSetupCompleted) "Completed" else "Incomplete",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (accountSetupCompleted) {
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
                            text = if (accountSetupCompleted) {
                                "Update your email, phone number, birthday, gender, city, and bio."
                            } else {
                                "Add your email, phone number, date of birth, gender, city, and bio."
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

            Spacer(modifier = Modifier.height(14.dp))

            // 5a-2. "Update Password" Card (re-authenticates, updates Firebase Auth, syncs users/{uid}/private/credentials)
            Surface(
                onClick = {
                    onClearPasswordUpdateError()
                    showUpdatePasswordDialog = true
                },
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_update_password_card")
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
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Update Password",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Change your sign-in password and sync your account credentials.",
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
                    onClick = {
                        FeedbackManager.playUiTap()
                        onSelectThemeMode(ThemeMode.DARK)
                    },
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
                    onClick = {
                        FeedbackManager.playUiTap()
                        onSelectThemeMode(ThemeMode.LIGHT)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("profile_theme_candy_card")
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            // 6b. Sound Effects & Haptic Feedback Preferences
            val soundEnabled by FeedbackManager.soundEnabled.collectAsStateWithLifecycle()
            val hapticsEnabled by FeedbackManager.hapticsEnabled.collectAsStateWithLifecycle()

            Text(
                text = "SOUND & HAPTICS",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_feedback_settings_card")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (soundEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                            contentDescription = null,
                            tint = chatColors.displayAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sound Effects",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Ludo dice, hops, captures & chat chimes",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = soundEnabled,
                            onCheckedChange = { enabled ->
                                FeedbackManager.setSoundEnabled(enabled)
                                if (enabled) FeedbackManager.playUiTap()
                            },
                            modifier = Modifier.testTag("profile_sound_switch")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Vibration,
                            contentDescription = null,
                            tint = chatColors.displayAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Haptic Feedback",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Tactile vibration pulses across game & UI",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = hapticsEnabled,
                            onCheckedChange = { enabled ->
                                FeedbackManager.setHapticsEnabled(enabled)
                                if (enabled) FeedbackManager.playUiTap()
                            },
                            modifier = Modifier.testTag("profile_haptics_switch")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // 7. Signature Purple-to-Amber Gradient Primary CTA
            GradientActionButton(
                text = stringResource(R.string.profile_edit_cta),
                icon = Icons.Outlined.Edit,
                onClick = {
                    FeedbackManager.playUiTap()
                    onEditProfile()
                },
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
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                    .padding(20.dp),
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
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Key,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Update Password",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Re-authenticates and saves your new password.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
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
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = currentPassword,
                    onValueChange = {
                        currentPassword = it
                        localError = null
                        onClearError()
                    },
                    label = { Text("Current Password") },
                    singleLine = true,
                    enabled = !isSaving,
                    visualTransformation = transformation,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_current_password_input")
                )

                OutlinedTextField(
                    value = newPassword,
                    onValueChange = {
                        newPassword = it
                        localError = null
                        onClearError()
                    },
                    label = { Text("New Password (min ${ChatSchemaConstants.MIN_PASSWORD_LENGTH} chars)") },
                    singleLine = true,
                    enabled = !isSaving,
                    visualTransformation = transformation,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_new_password_input")
                )

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        localError = null
                        onClearError()
                    },
                    label = { Text("Confirm New Password") },
                    singleLine = true,
                    enabled = !isSaving,
                    visualTransformation = transformation,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_confirm_password_input")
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
                        Text("Cancel")
                    }
                    Button(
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
                        enabled = !isSaving,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.testTag("update_password_save_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Updating...")
                        } else {
                            Text("Update Password")
                        }
                    }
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
    val chatColors = MorganThemeDefaults.chatColors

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
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                    .padding(20.dp),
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
                                    imageVector = Icons.Rounded.Badge,
                                    contentDescription = null,
                                    tint = chatColors.displayAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Set Up Account",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Saved directly to your Morgan account — no OTP or verification needed.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = contactEmail,
                    onValueChange = {
                        contactEmail = it.take(120)
                        localError = null
                        onClearError()
                    },
                    label = { Text("Email Address") },
                    placeholder = { Text("you@example.com") },
                    leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    enabled = !isSaving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_setup_email_input")
                )

                OutlinedTextField(
                    value = phoneNumber,
                    onValueChange = {
                        phoneNumber = it.take(30)
                        localError = null
                        onClearError()
                    },
                    label = { Text("Phone Number") },
                    placeholder = { Text("+91 98765 43210") },
                    leadingIcon = { Icon(Icons.Rounded.Phone, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    enabled = !isSaving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_setup_phone_input")
                )

                OutlinedTextField(
                    value = dateOfBirth,
                    onValueChange = {
                        dateOfBirth = it.take(24)
                        localError = null
                        onClearError()
                    },
                    label = { Text("Date of Birth (DD/MM/YYYY)") },
                    placeholder = { Text("15/08/2000") },
                    leadingIcon = { Icon(Icons.Rounded.Cake, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        IconButton(onClick = { openDatePicker() }, enabled = !isSaving) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = "Pick date of birth"
                            )
                        }
                    },
                    singleLine = true,
                    enabled = !isSaving,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_setup_dob_input")
                )

                OutlinedTextField(
                    value = displayName,
                    onValueChange = {
                        displayName = it.take(ChatSchemaConstants.MAX_DISPLAY_NAME_LENGTH)
                        localError = null
                        onClearError()
                    },
                    label = { Text("Display Name") },
                    placeholder = { Text("How friends see your name") },
                    leadingIcon = { Icon(Icons.Rounded.Badge, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    enabled = !isSaving,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_setup_displayname_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Gender",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                        gender = if (selected) "" else option
                                    }
                                },
                                shape = CircleShape,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Text(
                                    text = option,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = city,
                    onValueChange = {
                        city = it.take(80)
                        localError = null
                        onClearError()
                    },
                    label = { Text("City / Location") },
                    placeholder = { Text("e.g. Mumbai, Delhi, London") },
                    leadingIcon = { Icon(Icons.Rounded.LocationCity, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    enabled = !isSaving,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_setup_city_input")
                )

                OutlinedTextField(
                    value = bio,
                    onValueChange = {
                        bio = it.take(ChatSchemaConstants.MAX_BIO_LENGTH)
                        localError = null
                        onClearError()
                    },
                    label = { Text("Short Bio") },
                    placeholder = { Text("Tell people a bit about yourself") },
                    minLines = 2,
                    maxLines = 4,
                    enabled = !isSaving,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_setup_bio_input")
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
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            val cleanEmail = contactEmail.trim()
                            if (cleanEmail.isNotBlank() && (!cleanEmail.contains("@") || !cleanEmail.contains("."))) {
                                localError = "Enter a valid email address or leave it blank."
                                return@Button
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
                        enabled = !isSaving,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.testTag("account_setup_save_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Saving...")
                        } else {
                            Text("Save Account Details")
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
