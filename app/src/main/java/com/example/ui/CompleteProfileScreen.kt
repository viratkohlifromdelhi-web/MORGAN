package com.example.ui

import com.example.ui.theme.morganEngraving
import android.Manifest
import android.app.Activity
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.minimumInteractiveComponentSize
import com.example.data.LocationResult
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.VerifiedUser
import com.example.ui.components.NothingMatrixLoader
import com.example.ui.theme.nothingTokensFor
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ChatSchemaConstants
import com.example.data.FeedbackManager
import com.example.data.LocationHelper
import com.example.data.ProfileCompletionValidator
import com.example.ui.components.GradientActionButton
import com.example.ui.components.MorganLogoBadge
import com.example.ui.components.UserAvatar
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * Mandatory, non-dismissible Complete Profile Gate for Morgan users whose Firestore
 * `users/{uid}` document is missing a valid Display Name or unique Username.
 *
 * Phone and Email are strictly optional and validated ONLY if non-blank.
 * During account creation, requests exact GPS location (`ACCESS_FINE_LOCATION`) to
 * auto-detect the user's city or village and save coordinates to `users/{uid}`.
 */
@Composable
fun CompleteProfileScreen(
    viewModel: ChatWorkspaceViewModel,
    firebaseAuthEmail: String? = null,
    onDone: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = MorganTheme.colors

    val userProfile by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val privateDetails by viewModel.privateDetails.collectAsStateWithLifecycle()
    val isUploadingAvatar by viewModel.isUploadingAvatar.collectAsStateWithLifecycle()

    var displayName by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var phoneDigits by rememberSaveable { mutableStateOf("") }
    var bio by rememberSaveable { mutableStateOf("") }
    var city by rememberSaveable { mutableStateOf("") }

    var seededDisplayName by rememberSaveable { mutableStateOf(false) }
    var seededUsername by rememberSaveable { mutableStateOf(false) }
    var seededEmail by rememberSaveable { mutableStateOf(false) }
    var seededPhone by rememberSaveable { mutableStateOf(false) }
    var seededExtras by rememberSaveable { mutableStateOf(false) }

    var detectedLatitude by rememberSaveable { mutableStateOf<Double?>(null) }
    var detectedLongitude by rememberSaveable { mutableStateOf<Double?>(null) }
    var detectedLocationUpdatedAt by rememberSaveable { mutableStateOf<Long?>(null) }
    var isDetectingLocation by remember { mutableStateOf(false) }
    var locationStatusMessage by remember { mutableStateOf<String?>(null) }
    var locationAutoPrompted by rememberSaveable { mutableStateOf(false) }

    var attemptedSubmit by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var locationSettingsLauncherRef by remember { mutableStateOf<((IntentSenderRequest) -> Unit)?>(null) }

    fun fetchExactLocation() {
        if (isDetectingLocation) return
        isDetectingLocation = true
        locationStatusMessage = "Finding location..."
        scope.launch {
            val res = LocationHelper.fetchBestFix(context)
            isDetectingLocation = false
            when (res) {
                is LocationResult.Success -> {
                    val detected = res.location
                    if (LocationHelper.isValidCoordinate(detected.latitude, detected.longitude)) {
                        detectedLatitude = detected.latitude
                        detectedLongitude = detected.longitude
                        detectedLocationUpdatedAt = detected.updatedAtMs
                        if (detected.cityOrVillage.isNotBlank()) {
                            city = detected.cityOrVillage.take(80)
                        }
                        locationStatusMessage = LocationHelper.formatSavedStatus(detected)
                    } else {
                        locationStatusMessage = "Invalid GPS fix received. Try again near a window."
                    }
                }
                LocationResult.PermissionMissing -> {
                    locationStatusMessage = "Location permission needed — tap Detect to allow."
                }
                is LocationResult.SettingsResolutionRequired -> {
                    locationStatusMessage = "Turn on Google Location Accuracy to detect your location."
                    val launcher = locationSettingsLauncherRef
                    if (launcher != null) {
                        runCatching {
                            val req = IntentSenderRequest.Builder(res.exception.resolution).build()
                            launcher(req)
                        }
                    }
                }
                is LocationResult.LocationServicesOff -> {
                    locationStatusMessage = res.message
                }
                is LocationResult.Unavailable -> {
                    locationStatusMessage = res.reason
                }
            }
        }
    }

    val locationSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            fetchExactLocation()
        } else {
            locationStatusMessage = "Google Location Accuracy is off. You can enter your city manually."
        }
    }
    LaunchedEffect(locationSettingsLauncher) {
        locationSettingsLauncherRef = { req -> locationSettingsLauncher.launch(req) }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            LocationHelper.hasAnyLocationPermission(context)
        if (granted) {
            fetchExactLocation()
        } else {
            locationStatusMessage = "Location skipped — tap Detect anytime or enter your city/village manually."
        }
    }

    // Explicit opt-in: wait for the user to tap Detect before requesting GPS coordinates
    LaunchedEffect(Unit) {
        if (!locationAutoPrompted) {
            locationAutoPrompted = true
        }
    }

    // Pre-fill any fields already available so returning users only fill what's missing
    LaunchedEffect(userProfile, privateDetails, firebaseAuthEmail) {
        val profile = userProfile
        if (!seededDisplayName) {
            val candidateName = profile?.displayName?.trim().orEmpty()
            if (candidateName.isNotBlank() && !candidateName.equals("Morgan User", ignoreCase = true)) {
                displayName = candidateName
                seededDisplayName = true
            }
        }
        if (!seededUsername) {
            val candidateUser = profile?.username?.trim()
                ?.ifBlank { privateDetails?.username?.trim().orEmpty() }
                .orEmpty()
            if (candidateUser.isNotBlank()) {
                username = ProfileCompletionValidator.normalizeUsername(candidateUser)
                seededUsername = true
            }
        }
        if (!seededEmail) {
            val candidateEmail = ProfileCompletionValidator.resolveEmail(
                profile = profile,
                privateDetails = privateDetails,
                firebaseAuthEmail = firebaseAuthEmail
            )
            if (candidateEmail.isNotBlank()) {
                email = candidateEmail
                seededEmail = true
            }
        }
        if (!seededPhone) {
            val candidatePhone = ProfileCompletionValidator.resolvePhone(profile, privateDetails)
            val extracted = ProfileCompletionValidator.extractTenDigits(candidatePhone)
            if (extracted.isNotBlank()) {
                phoneDigits = extracted
                seededPhone = true
            }
        }
        if (!seededExtras && profile != null) {
            if (bio.isBlank() && profile.bio.isNotBlank()) bio = profile.bio
            if (city.isBlank() && profile.city.isNotBlank()) city = profile.city
            if (detectedLatitude == null && profile.latitude != null) detectedLatitude = profile.latitude
            if (detectedLongitude == null && profile.longitude != null) detectedLongitude = profile.longitude
            if (detectedLocationUpdatedAt == null && profile.locationUpdatedAt != null) {
                detectedLocationUpdatedAt = profile.locationUpdatedAt
            }
            seededExtras = true
        }
    }

    // Strict non-dismissible gate: block hardware/gesture Back until profile is saved
    BackHandler(enabled = true) {
        // Intentionally blocked — profile completion is mandatory
    }

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.uploadAvatarUri(context, uri)
        }
    }

    val isNameValid = ProfileCompletionValidator.isValidDisplayName(displayName)
    val normalizedUsername = ProfileCompletionValidator.normalizeUsername(username)
    val isUsernameValid = ProfileCompletionValidator.isValidUsername(normalizedUsername)
    val isEmailValid = ProfileCompletionValidator.isOptionalEmailValid(email)
    val isPhoneValid = ProfileCompletionValidator.isOptionalTenDigitNumberValid(phoneDigits)
    val isFormValid = isNameValid && isUsernameValid && isEmailValid && isPhoneValid

    val showNameError = (attemptedSubmit || displayName.isNotEmpty()) && !isNameValid
    val showUsernameError = (attemptedSubmit || username.isNotEmpty()) && !isUsernameValid
    val showEmailError = email.isNotBlank() && !isEmailValid
    val showPhoneError = phoneDigits.isNotBlank() && !isPhoneValid

    val completedCount = listOf(isNameValid, isUsernameValid).count { it }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .testTag("complete_profile_gate_screen")
    ) {
        com.example.ui.theme.MorganTabHeaderBackdrop(height = 180.dp)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .widthIn(max = 520.dp)
                .align(Alignment.TopCenter)
        ) {
            // Mandatory status badge + Morgan brand badge (NO Skip button)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    MorganLogoBadge(size = 22.dp)
                    Text(
                        text = "MORGAN",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.4.sp
                        ),
                        color = colors.textSecondary
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = colors.primaryContainer,
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "REQUIRED SETUP · $completedCount/2",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp
                            ),
                            color = colors.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Complete your profile",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Pick your display name and unique username to enter Morgan. Phone and email are completely optional.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Optional Avatar Picker row
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !isUploadingAvatar) {
                                avatarPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .testTag("onboarding_avatar_picker"),
                        contentAlignment = Alignment.Center
                    ) {
                        UserAvatar(
                            name = displayName.ifBlank { userProfile?.displayName ?: "Me" },
                            photoUrl = userProfile?.photoURL.orEmpty(),
                            size = 64.dp
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.28f)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isUploadingAvatar) {
                                NothingMatrixLoader(
                                    sizeDp = 22.dp,
                                    tokens = nothingTokensFor(isDark = true).copy(
                                        inkPrimary = Color.White,
                                        nothingRed = Color.White
                                    )
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AddAPhoto,
                                    contentDescription = "Upload profile photo",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Profile photo (optional)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Tap the avatar to pick a photo from your gallery.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Required Identity & Contact Fields Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Required Details",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textPrimary
                    )

                    // 1. Display Name (min 2 chars)
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = {
                            if (it.length <= ChatSchemaConstants.MAX_DISPLAY_NAME_LENGTH) {
                                displayName = it
                                errorMessage = null
                            }
                        },
                        label = { Text("Display Name *") },
                        placeholder = { Text("e.g., Aarav Sharma") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(19.dp))
                        },
                        trailingIcon = if (isNameValid) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Valid display name",
                                    tint = colors.secondary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        } else null,
                        isError = showNameError,
                        supportingText = {
                            if (showNameError) {
                                Text("Enter at least 2 characters for your display name")
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_display_name_input")
                    )

                    // 2. Username (min 3 lowercase handle)
                    OutlinedTextField(
                        value = username,
                        onValueChange = { raw ->
                            val filtered = raw.lowercase()
                                .filter { ch -> ch in 'a'..'z' || ch in '0'..'9' || ch == '_' }
                                .take(24)
                            username = filtered
                            errorMessage = null
                        },
                        label = { Text("Username *") },
                        placeholder = { Text("e.g., aarav_07") },
                        leadingIcon = {
                            Icon(Icons.Rounded.AlternateEmail, contentDescription = null, modifier = Modifier.size(19.dp))
                        },
                        trailingIcon = if (isUsernameValid) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Valid username",
                                    tint = colors.secondary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        } else null,
                        isError = showUsernameError,
                        supportingText = {
                            if (showUsernameError) {
                                Text("Use 3–24 lowercase letters, numbers, or underscores")
                            } else {
                                Text("Your public handle: @${normalizedUsername.ifBlank { "username" }}")
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Next
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_username_input")
                    )

                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Exact Location & Auto City/Village Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Location & City / Village",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Auto-filled via exact GPS on signup",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = colors.primaryContainer,
                            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable(enabled = !isDetectingLocation) {
                                    FeedbackManager.playUiTap()
                                    if (LocationHelper.hasAnyLocationPermission(context)) {
                                        fetchExactLocation()
                                    } else {
                                        locationPermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    }
                                }
                                .testTag("complete_profile_detect_location_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (isDetectingLocation) {
                                    NothingMatrixLoader(
                                        sizeDp = 16.dp,
                                        tokens = nothingTokensFor(colors.isDark).copy(
                                            inkPrimary = colors.primary,
                                            nothingRed = colors.primary
                                        )
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.MyLocation,
                                        contentDescription = "Detect exact location",
                                        tint = colors.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                Text(
                                    text = if (isDetectingLocation) "Locating..." else "Detect",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = colors.primary
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = city,
                        onValueChange = { city = it.take(80) },
                        label = { Text("City / Village") },
                        placeholder = { Text("Auto-detected from GPS or type manually") },
                        leadingIcon = {
                            Icon(Icons.Rounded.LocationCity, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        supportingText = locationStatusMessage?.let { status ->
                            { Text(status) }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_city_input")
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Optional Contact & Bio Card (Phone, Email, Bio — all strictly optional)
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Optional Details",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Leave phone or email blank if you'd rather skip them.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }

                    // Optional Email Address (validated ONLY if typed)
                    OutlinedTextField(
                        value = email,
                        onValueChange = {
                            email = it.trim().take(254)
                            errorMessage = null
                        },
                        label = { Text("Email (Optional)") },
                        placeholder = { Text("you@example.com") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(19.dp))
                        },
                        trailingIcon = if (email.isNotBlank() && isEmailValid) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Valid email",
                                    tint = colors.secondary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        } else null,
                        isError = showEmailError,
                        supportingText = {
                            if (showEmailError) {
                                Text("Enter a valid email address or leave it blank")
                            } else {
                                Text("Optional — skip or add for account contact")
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_gmail_input")
                    )

                    // Optional Phone Number (+91 prefix + 10 digits — validated ONLY if typed)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = colors.surfaceElevated,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (showPhoneError) MaterialTheme.colorScheme.error else colors.hairline
                                ),
                                modifier = Modifier
                                    .padding(top = 8.dp)
                                    .height(56.dp)
                                    .testTag("onboarding_phone_prefix_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = "🇮🇳",
                                        fontSize = 15.sp
                                    )
                                    Text(
                                        text = "+91",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = colors.textPrimary
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = phoneDigits,
                                onValueChange = { raw ->
                                    phoneDigits = raw.filter { ch -> ch.isDigit() }.take(10)
                                    errorMessage = null
                                },
                                label = { Text("Phone (Optional)") },
                                placeholder = { Text("10-digit mobile number") },
                                trailingIcon = if (phoneDigits.isNotBlank() && isPhoneValid) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "Valid 10-digit phone",
                                            tint = colors.secondary,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                } else null,
                                isError = showPhoneError,
                                supportingText = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (showPhoneError) {
                                                "Enter 10 digits or leave blank"
                                            } else {
                                                "Optional — no OTP required"
                                            }
                                        )
                                        if (phoneDigits.isNotEmpty()) {
                                            Text(
                                                text = "${phoneDigits.length}/10 digits",
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isPhoneValid) colors.secondary else colors.textSecondary
                                            )
                                        }
                                    }
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Next
                                ),
                                colors = OutlinedTextFieldDefaults.colors(),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("onboarding_phone_input")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = bio,
                        onValueChange = {
                            if (it.length <= ChatSchemaConstants.MAX_BIO_LENGTH) bio = it
                        },
                        label = { Text("Bio (Optional)") },
                        placeholder = { Text("A quick line about you") },
                        minLines = 2,
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_bio_input")
                    )
                }
            }

            errorMessage?.let { err ->
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            GradientActionButton(
                text = if (isSaving) "Saving Profile..." else "Save & Continue",
                icon = Icons.Rounded.Check,
                isLoading = isSaving,
                enabled = !isSaving,
                onClick = {
                    FeedbackManager.playUiTap()
                    attemptedSubmit = true
                    if (!isFormValid) {
                        errorMessage = when {
                            !isNameValid -> "Enter a display name (at least 2 characters)."
                            !isUsernameValid -> "Enter a valid username (3–24 lowercase letters, numbers, or underscores)."
                            !isEmailValid -> "Enter a valid email address or leave it blank."
                            else -> "Enter a valid 10-digit mobile number or leave it blank."
                        }
                        return@GradientActionButton
                    }
                    isSaving = true
                    errorMessage = null
                    scope.launch {
                        val res = viewModel.saveMandatoryProfile(
                            displayName = displayName.trim(),
                            username = normalizedUsername,
                            email = email.trim(),
                            tenDigitPhone = phoneDigits,
                            bio = bio.trim(),
                            city = city.trim(),
                            latitude = detectedLatitude,
                            longitude = detectedLongitude,
                            locationUpdatedAt = detectedLocationUpdatedAt
                        )
                        isSaving = false
                        res.onSuccess {
                            onDone()
                        }.onFailure { err ->
                            errorMessage = err.localizedMessage ?: "Couldn't save your profile. Please try again."
                        }
                    }
                },
                modifier = Modifier.testTag("onboarding_save_button")
            )

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
