package com.example.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import kotlinx.coroutines.CancellationException
import java.security.MessageDigest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AuthIdentityHelper
import com.example.data.AuthOutcome
import com.example.data.ChatSchemaConstants
import com.example.data.DiagnosticErrorFormatter
import com.example.data.FirebaseProvider
import com.example.data.ThemeMode
import com.example.data.UserIdAuthService
import com.example.ui.components.ConnectionDiagnosticsDialog
import com.example.ui.components.CopyableErrorBanner
import com.example.ui.components.GradientActionButton
import com.example.ui.components.ScallopedStickerBadge
import com.example.ui.theme.CandyOrange
import com.example.ui.theme.MorganThemeDefaults
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    themeMode: ThemeMode,
    onCycleTheme: () -> Unit,
    onAuthSuccess: (uid: String, isNewSignup: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val chatColors = MorganThemeDefaults.chatColors

    // 0 = Log In, 1 = Sign Up
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var loginIdentifier by rememberSaveable { mutableStateOf("") }
    var loginPassword by rememberSaveable { mutableStateOf("") }
    var signupUserId by rememberSaveable { mutableStateOf("") }
    var signupPassword by rememberSaveable { mutableStateOf("") }
    var signupDisplayName by rememberSaveable { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    var isSubmitting by remember { mutableStateOf(false) }
    var isGoogleSigningIn by remember { mutableStateOf(false) }
    var googleSignInStage by remember { mutableStateOf<String?>(null) }
    var isSendingReset by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var showDiagnostics by remember { mutableStateOf(false) }

    val normalizedSignupId = AuthIdentityHelper.normalizeUserId(signupUserId)
    val isSignupIdValid = ChatSchemaConstants.USERNAME_REGEX.matches(normalizedSignupId)

    val appSigningSha1 = remember(context) { readAppSigningSha1(context) }
    var activeGoogleWebClientId by remember { mutableStateOf("") }

    fun formatGoogleSignInError(detail: String, clientIdUsed: String): String = buildString {
        append(detail)
        append("\nPackage: ")
        append(context.packageName)
        append("\nAPK SHA-1: ")
        append(appSigningSha1)
        if (clientIdUsed.isNotBlank()) {
            append("\nWeb Client ID: ")
            append(clientIdUsed)
        }
    }

    fun completeGoogleFirebaseSignIn(
        idToken: String,
        displayName: String?,
        photoUrl: String?,
        clientIdUsed: String
    ) {
        scope.launch {
            try {
                val db = FirebaseProvider.getFirestore(context.applicationContext).getOrThrow()
                googleSignInStage = "2/3 Signing into Firebase..."
                when (
                    val outcome = UserIdAuthService.signInWithGoogleIdToken(
                        db = db,
                        idToken = idToken,
                        fallbackDisplayName = displayName,
                        fallbackPhotoUrl = photoUrl,
                        onStageChange = { stage -> googleSignInStage = stage }
                    )
                ) {
                    is AuthOutcome.Success -> {
                        onAuthSuccess(outcome.uid, outcome.isNewSignup)
                    }
                    is AuthOutcome.Failure -> {
                        errorMessage = formatGoogleSignInError(outcome.message, clientIdUsed)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Auth", "Firebase Google token sign-in failed: ${e.message}", e)
                errorMessage = formatGoogleSignInError(
                    "${e::class.java.simpleName}: ${e.message}",
                    clientIdUsed
                )
            } finally {
                isGoogleSigningIn = false
                googleSignInStage = null
            }
        }
    }

    @Suppress("DEPRECATION")
    val legacyGoogleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            val idToken = account?.idToken?.trim().orEmpty()
            if (idToken.isBlank()) {
                isGoogleSigningIn = false
                googleSignInStage = null
                errorMessage = formatGoogleSignInError(
                    "Classic Google Sign-In returned an empty ID token (resultCode=${result.resultCode}).",
                    activeGoogleWebClientId
                )
            } else {
                completeGoogleFirebaseSignIn(
                    idToken = idToken,
                    displayName = account?.displayName,
                    photoUrl = account?.photoUrl?.toString(),
                    clientIdUsed = activeGoogleWebClientId
                )
            }
        } catch (e: ApiException) {
            Log.e("Auth", "Classic Google Sign-In failed (status=${e.statusCode}): ${e.message}", e)
            isGoogleSigningIn = false
            googleSignInStage = null
            errorMessage = formatGoogleSignInError(
                "ApiException(statusCode=${e.statusCode}): ${e.message}",
                activeGoogleWebClientId
            )
        } catch (e: Exception) {
            Log.e("Auth", "Classic Google Sign-In error: ${e.message}", e)
            isGoogleSigningIn = false
            googleSignInStage = null
            errorMessage = formatGoogleSignInError(
                "${e::class.java.simpleName}: ${e.message}",
                activeGoogleWebClientId
            )
        }
    }

    @Suppress("DEPRECATION")
    fun launchLegacyGoogleSignIn(activity: Activity, webClientId: String) {
        try {
            googleSignInStage = "1/3 Opening classic Google Sign-In..."
            val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(webClientId)
                .requestEmail()
                .build()
            val googleSignInClient = GoogleSignIn.getClient(activity, gso)
            googleSignInClient.signOut().addOnCompleteListener {
                legacyGoogleSignInLauncher.launch(googleSignInClient.signInIntent)
            }
        } catch (e: Exception) {
            Log.e("Auth", "Failed to launch classic Google Sign-In: ${e.message}", e)
            isGoogleSigningIn = false
            googleSignInStage = null
            errorMessage = formatGoogleSignInError(
                "LegacyGoogleSignInError: ${e::class.java.simpleName}: ${e.message}",
                webClientId
            )
        }
    }

    val submitGoogleSignIn: () -> Unit = {
        if (!isSubmitting && !isGoogleSigningIn) {
            errorMessage = null
            infoMessage = null
            val activity = context.findActivity()
            if (activity == null) {
                errorMessage = "Unable to resolve Activity context"
            } else {
                val webClientId = runCatching {
                    context.getString(R.string.default_web_client_id)
                        .replace(Regex("\\s+"), "")
                        .trim()
                }.getOrDefault("")

                if (webClientId.isBlank()) {
                    errorMessage = formatGoogleSignInError(
                        "Missing default_web_client_id from app/google-services.json.",
                        ""
                    )
                } else {
                    activeGoogleWebClientId = webClientId
                    isGoogleSigningIn = true
                    googleSignInStage = "1/3 Opening Google account chooser..."
                    scope.launch {
                        val startedAtMs = SystemClock.elapsedRealtime()
                        var handedOffToLegacy = false
                        var handedOffToFirebase = false
                        try {
                            val credentialManager = CredentialManager.create(activity)
                            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = webClientId).build()
                            val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
                            val cred = credentialManager.getCredential(activity, request).credential
                            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                                val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                                handedOffToFirebase = true
                                completeGoogleFirebaseSignIn(
                                    idToken = googleCred.idToken,
                                    displayName = googleCred.displayName,
                                    photoUrl = googleCred.profilePictureUri?.toString(),
                                    clientIdUsed = webClientId
                                )
                            } else {
                                errorMessage = formatGoogleSignInError(
                                    "UnexpectedCredentialType: ${cred.type}",
                                    webClientId
                                )
                            }
                        } catch (e: GetCredentialCancellationException) {
                            val elapsedMs = SystemClock.elapsedRealtime() - startedAtMs
                            Log.w("Auth", "Google Sign-In cancelled after ${elapsedMs}ms: ${e.message}", e)
                            if (elapsedMs < 2_500L) {
                                // Immediate OEM / Credential Manager cancellation — automatically fall back to classic GoogleSignIn
                                handedOffToLegacy = true
                                launchLegacyGoogleSignIn(activity, webClientId)
                            } else {
                                errorMessage = formatGoogleSignInError(
                                    "${e::class.java.simpleName}: ${e.message}",
                                    webClientId
                                )
                            }
                        } catch (e: NoCredentialException) {
                            Log.w("Auth", "No Credential Manager Google credentials; falling back to classic GoogleSignIn: ${e.message}", e)
                            handedOffToLegacy = true
                            launchLegacyGoogleSignIn(activity, webClientId)
                        } catch (e: GetCredentialException) {
                            Log.e("Auth", "Credential Manager error; falling back to classic GoogleSignIn: ${e.message}", e)
                            handedOffToLegacy = true
                            launchLegacyGoogleSignIn(activity, webClientId)
                        } catch (e: GoogleIdTokenParsingException) {
                            Log.e("Auth", "Google ID token parse error: ${e.message}", e)
                            errorMessage = formatGoogleSignInError(
                                "${e::class.java.simpleName}: ${e.message}",
                                webClientId
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.e("Auth", "Google Sign-In failed: ${e.message}", e)
                            errorMessage = formatGoogleSignInError(
                                "${e::class.java.simpleName}: ${e.message}",
                                webClientId
                            )
                        } finally {
                            if (!handedOffToLegacy && !handedOffToFirebase) {
                                isGoogleSigningIn = false
                                googleSignInStage = null
                            }
                        }
                    }
                }
            }
        }
    }

    val submitLogin: () -> Unit = {
        if (!isSubmitting && !isSendingReset) {
            errorMessage = null
            infoMessage = null
            isSubmitting = true
            scope.launch {
                val db = FirebaseProvider.getFirestore(context.applicationContext).getOrElse { err ->
                    isSubmitting = false
                    errorMessage = err.localizedMessage ?: "Firebase is not configured for this build."
                    return@launch
                }
                when (val outcome = UserIdAuthService.signInWithUserIdOrGmail(db, loginIdentifier, loginPassword)) {
                    is AuthOutcome.Success -> {
                        isSubmitting = false
                        onAuthSuccess(outcome.uid, false)
                    }
                    is AuthOutcome.Failure -> {
                        isSubmitting = false
                        errorMessage = outcome.message
                    }
                }
            }
        }
    }

    val submitPasswordReset: () -> Unit = {
        if (!isSubmitting && !isSendingReset) {
            errorMessage = null
            infoMessage = null
            isSendingReset = true
            scope.launch {
                val db = FirebaseProvider.getFirestore(context.applicationContext).getOrElse { err ->
                    isSendingReset = false
                    errorMessage = err.localizedMessage ?: "Firebase is not configured for this build."
                    return@launch
                }
                UserIdAuthService.sendPasswordReset(db, loginIdentifier)
                    .onSuccess { msg ->
                        isSendingReset = false
                        infoMessage = msg
                    }
                    .onFailure { err ->
                        isSendingReset = false
                        errorMessage = err.localizedMessage ?: "Couldn't send password reset email."
                    }
            }
        }
    }

    val submitSignup: () -> Unit = {
        if (!isSubmitting) {
            errorMessage = null
            isSubmitting = true
            scope.launch {
                val db = FirebaseProvider.getFirestore(context.applicationContext).getOrElse { err ->
                    isSubmitting = false
                    errorMessage = err.localizedMessage ?: "Firebase is not configured for this build."
                    return@launch
                }
                when (
                    val outcome = UserIdAuthService.signUpWithUserId(
                        db = db,
                        rawUserId = signupUserId,
                        password = signupPassword,
                        rawDisplayName = signupDisplayName
                    )
                ) {
                    is AuthOutcome.Success -> {
                        isSubmitting = false
                        onAuthSuccess(outcome.uid, true)
                    }
                    is AuthOutcome.Failure -> {
                        isSubmitting = false
                        errorMessage = outcome.message
                    }
                }
            }
        }
    }

    val backgroundBrush = if (chatColors.isNoirDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF151020),
                MaterialTheme.colorScheme.background,
                Color(0xFF0B0B0E)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                MaterialTheme.colorScheme.background,
                Color(0xFFFAF7F0)
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundBrush)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
    ) {
        // Quick Noir Social <-> Candy Pop pill switcher in top corner
        Surface(
            onClick = onCycleTheme,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
                .testTag("auth_theme_toggle_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (chatColors.isNoirDark) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                    contentDescription = stringResource(R.string.chats_theme_toggle_desc),
                    tint = chatColors.displayAccent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (chatColors.isNoirDark) {
                        stringResource(R.string.theme_noir_label)
                    } else {
                        stringResource(R.string.theme_candy_label)
                    },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp)
                .widthIn(max = 460.dp)
                .align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Spacer(modifier = Modifier.height(28.dp))

            ScallopedStickerBadge(
                label = stringResource(R.string.auth_instant_badge),
                compact = false,
                tiltDegrees = -2.5f
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = stringResource(R.string.app_name).uppercase(),
                style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Black),
                color = if (chatColors.isNoirDark) Color.White else chatColors.displayAccent,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = stringResource(R.string.auth_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 10.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Main Auth Card
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    // Segmented Log In / Sign Up pill bar
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AuthModeSegment(
                                label = stringResource(R.string.auth_tab_login),
                                selected = selectedTab == 0,
                                isNoirDark = chatColors.isNoirDark,
                                onClick = {
                                    selectedTab = 0
                                    errorMessage = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("auth_tab_login")
                            )
                            AuthModeSegment(
                                label = stringResource(R.string.auth_tab_signup),
                                selected = selectedTab == 1,
                                isNoirDark = chatColors.isNoirDark,
                                onClick = {
                                    selectedTab = 1
                                    errorMessage = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("auth_tab_signup")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    AnimatedVisibility(
                        visible = errorMessage != null,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        CopyableErrorBanner(
                            message = errorMessage.orEmpty(),
                            onDismiss = { errorMessage = null },
                            modifier = Modifier.padding(bottom = 14.dp)
                        )
                    }

                    AnimatedVisibility(
                        visible = infoMessage != null,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 14.dp)
                                .testTag("auth_info_banner")
                        ) {
                            Text(
                                text = infoMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            )
                        }
                    }

                    AnimatedContent(
                        targetState = selectedTab,
                        label = "auth_tab_transition"
                    ) { tab ->
                        if (tab == 0) {
                            // --- LOG IN FORM ---
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OutlinedTextField(
                                    value = loginIdentifier,
                                    onValueChange = {
                                        loginIdentifier = it
                                        errorMessage = null
                                    },
                                    label = { Text(stringResource(R.string.auth_login_identifier_label)) },
                                    placeholder = { Text(stringResource(R.string.auth_login_identifier_placeholder)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.AlternateEmail,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Email,
                                        imeAction = ImeAction.Next
                                    ),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("login_identifier_input")
                                )

                                OutlinedTextField(
                                    value = loginPassword,
                                    onValueChange = {
                                        loginPassword = it
                                        errorMessage = null
                                    },
                                    label = { Text(stringResource(R.string.auth_password_label)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    trailingIcon = {
                                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                            Icon(
                                                imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = stringResource(R.string.auth_toggle_password_desc)
                                            )
                                        }
                                    },
                                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(onDone = { submitLogin() }),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("login_password_input")
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = submitPasswordReset,
                                        enabled = !isSubmitting && !isSendingReset,
                                        modifier = Modifier.testTag("login_reset_password_button")
                                    ) {
                                        Text(
                                            text = if (isSendingReset) {
                                                stringResource(R.string.auth_sending_reset)
                                            } else {
                                                stringResource(R.string.auth_forgot_password)
                                            },
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = chatColors.displayAccent
                                        )
                                    }
                                }

                                GradientActionButton(
                                    text = if (isSubmitting) {
                                        stringResource(R.string.auth_signing_in)
                                    } else {
                                        stringResource(R.string.auth_login_cta)
                                    },
                                    icon = Icons.AutoMirrored.Rounded.Login,
                                    isLoading = isSubmitting,
                                    enabled = !isSubmitting && !isSendingReset && loginIdentifier.isNotBlank() && loginPassword.isNotEmpty(),
                                    onClick = submitLogin,
                                    modifier = Modifier.testTag("login_submit_button")
                                )
                            }
                        } else {
                            // --- INSTANT SIGN UP FORM ---
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OutlinedTextField(
                                    value = signupUserId,
                                    onValueChange = { raw ->
                                        signupUserId = raw.replace(" ", "").take(21)
                                        errorMessage = null
                                    },
                                    label = { Text(stringResource(R.string.auth_userid_label)) },
                                    placeholder = { Text(stringResource(R.string.auth_userid_placeholder)) },
                                    prefix = { Text("@") },
                                    trailingIcon = {
                                        if (isSignupIdValid) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Valid User ID",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    },
                                    supportingText = {
                                        Text(
                                            text = if (signupUserId.isNotBlank() && !isSignupIdValid) {
                                                stringResource(R.string.auth_userid_hint_error)
                                            } else {
                                                stringResource(R.string.auth_userid_hint)
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (signupUserId.isNotBlank() && !isSignupIdValid) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Ascii,
                                        imeAction = ImeAction.Next
                                    ),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("signup_userid_input")
                                )

                                OutlinedTextField(
                                    value = signupPassword,
                                    onValueChange = {
                                        signupPassword = it
                                        errorMessage = null
                                    },
                                    label = { Text(stringResource(R.string.auth_password_label)) },
                                    placeholder = { Text(stringResource(R.string.auth_password_min_hint)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    trailingIcon = {
                                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                            Icon(
                                                imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = stringResource(R.string.auth_toggle_password_desc)
                                            )
                                        }
                                    },
                                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        imeAction = ImeAction.Next
                                    ),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("signup_password_input")
                                )

                                OutlinedTextField(
                                    value = signupDisplayName,
                                    onValueChange = {
                                        if (it.length <= ChatSchemaConstants.MAX_DISPLAY_NAME_LENGTH) {
                                            signupDisplayName = it
                                        }
                                    },
                                    label = { Text(stringResource(R.string.auth_display_name_optional)) },
                                    placeholder = { Text(stringResource(R.string.auth_display_name_placeholder)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Badge,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Words,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(onDone = { submitSignup() }),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("signup_display_name_input")
                                )

                                Text(
                                    text = stringResource(R.string.auth_no_verification_note),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                GradientActionButton(
                                    text = if (isSubmitting) {
                                        stringResource(R.string.auth_creating_account)
                                    } else {
                                        stringResource(R.string.auth_signup_cta)
                                    },
                                    icon = Icons.Rounded.PersonAdd,
                                    isLoading = isSubmitting,
                                    enabled = !isSubmitting && isSignupIdValid && signupPassword.length >= ChatSchemaConstants.MIN_PASSWORD_LENGTH,
                                    onClick = submitSignup,
                                    modifier = Modifier.testTag("signup_submit_button")
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Text(
                            text = stringResource(R.string.auth_or_divider).uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedButton(
                        onClick = submitGoogleSignIn,
                        enabled = !isSubmitting && !isGoogleSigningIn,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("google_sign_in_button")
                    ) {
                        if (isGoogleSigningIn) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = googleSignInStage ?: "1/3 Opening Google account chooser...",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("google_sign_in_stage_text")
                                )
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.auth_google_continue),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = { showDiagnostics = true },
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("auth_connection_check_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NetworkCheck,
                            contentDescription = null,
                            tint = chatColors.displayAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = stringResource(R.string.diag_button_label),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            val footerProjectId = remember {
                runCatching { com.google.firebase.FirebaseApp.getInstance().options.projectId }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: "uninitialized"
            }
            val footerDatabaseId = FirebaseProvider.FIRESTORE_DATABASE_ID
            Text(
                text = "Project: $footerProjectId | DB: $footerDatabaseId",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .testTag("auth_firebase_footer")
            )
        }

        if (showDiagnostics) {
            ConnectionDiagnosticsDialog(onDismiss = { showDiagnostics = false })
        }
    }
}

private fun readAppSigningSha1(context: Context): String = runCatching {
    val pm = context.packageManager
    val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        val signingInfo = info.signingInfo
        when {
            signingInfo == null -> emptyArray()
            signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners
            else -> signingInfo.signingCertificateHistory
        }
    } else {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures ?: emptyArray()
    }
    val certBytes = signatures.firstOrNull()?.toByteArray() ?: return@runCatching "unavailable"
    val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
    digest.joinToString(":") { b -> "%02X".format(b) }
}.getOrDefault("unavailable")

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun AuthModeSegment(
    label: String,
    selected: Boolean,
    isNoirDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = when {
        selected && isNoirDark -> Color.White
        selected && !isNoirDark -> CandyOrange
        else -> Color.Transparent
    }
    val fg = when {
        selected && isNoirDark -> Color(0xFF0B0B0E)
        selected && !isNoirDark -> Color.White
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = bg,
        modifier = modifier.height(44.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
                ),
                color = fg
            )
        }
    }
}
