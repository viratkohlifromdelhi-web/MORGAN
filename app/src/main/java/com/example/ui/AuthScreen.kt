package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AuthOutcome
import com.example.data.ChatSchemaConstants
import com.example.data.FirebaseProvider
import com.example.data.ThemeMode
import com.example.data.UserIdAuthService
import com.example.ui.components.ScallopedStickerBadge
import com.example.ui.theme.NoirGradientAmber
import com.example.ui.theme.NoirGradientPurple
import kotlinx.coroutines.launch

private enum class AuthTab {
    SIGN_IN,
    CREATE_ACCOUNT
}

@Composable
fun AuthScreen(
    themeMode: ThemeMode,
    onCycleTheme: () -> Unit,
    forcedSignOutMessage: String? = null,
    onDismissForcedMessage: () -> Unit = {},
    onAuthSuccess: (uid: String, isNewSignup: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    var activeTab by rememberSaveable { mutableStateOf(AuthTab.SIGN_IN) }

    // Sign In state
    var signInUsername by rememberSaveable { mutableStateOf("") }
    var signInPassword by rememberSaveable { mutableStateOf("") }
    var signInPasswordVisible by rememberSaveable { mutableStateOf(false) }

    // Create Account state
    var signUpUsername by rememberSaveable { mutableStateOf("") }
    var signUpDisplayName by rememberSaveable { mutableStateOf("") }
    var signUpPassword by rememberSaveable { mutableStateOf("") }
    var signUpConfirmPassword by rememberSaveable { mutableStateOf("") }
    var signUpPasswordVisible by rememberSaveable { mutableStateOf(false) }
    var signUpConfirmVisible by rememberSaveable { mutableStateOf(false) }

    var isSubmitting by rememberSaveable { mutableStateOf(false) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }

    fun submitSignIn() {
        if (isSubmitting) return
        focusManager.clearFocus()
        errorMessage = null
        onDismissForcedMessage()
        val dbResult = FirebaseProvider.getFirestore(context.applicationContext)
        val db = dbResult.getOrNull()
        if (db == null) {
            errorMessage = dbResult.exceptionOrNull()?.localizedMessage ?: "Cloud Firestore is unavailable."
            return
        }
        isSubmitting = true
        scope.launch {
            val outcome = UserIdAuthService.signInWithUsernameOrEmail(
                db = db,
                rawIdentifier = signInUsername,
                password = signInPassword
            )
            isSubmitting = false
            when (outcome) {
                is AuthOutcome.Success -> onAuthSuccess(outcome.uid, false)
                is AuthOutcome.Failure -> errorMessage = outcome.message
            }
        }
    }

    fun submitCreateAccount() {
        if (isSubmitting) return
        focusManager.clearFocus()
        errorMessage = null
        onDismissForcedMessage()
        val dbResult = FirebaseProvider.getFirestore(context.applicationContext)
        val db = dbResult.getOrNull()
        if (db == null) {
            errorMessage = dbResult.exceptionOrNull()?.localizedMessage ?: "Cloud Firestore is unavailable."
            return
        }
        isSubmitting = true
        scope.launch {
            val outcome = UserIdAuthService.signUpWithUserId(
                db = db,
                rawUserId = signUpUsername,
                password = signUpPassword,
                confirmPassword = signUpConfirmPassword,
                rawDisplayName = signUpDisplayName
            )
            isSubmitting = false
            when (outcome) {
                is AuthOutcome.Success -> onAuthSuccess(outcome.uid, true)
                is AuthOutcome.Failure -> errorMessage = outcome.message
            }
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        focusedLabelColor = MaterialTheme.colorScheme.primary,
        unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .testTag("auth_screen")
    ) {
        // Subtle editorial header backdrop
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            NoirGradientPurple.copy(alpha = 0.22f),
                            NoirGradientAmber.copy(alpha = 0.08f),
                            Color.Transparent
                        )
                    )
                )
        )

        // Top-right theme cycler
        IconButton(
            onClick = onCycleTheme,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .size(48.dp)
                .testTag("auth_theme_toggle")
        ) {
            val icon = when (themeMode) {
                ThemeMode.DARK -> Icons.Rounded.DarkMode
                ThemeMode.LIGHT -> Icons.Rounded.LightMode
                ThemeMode.SYSTEM -> Icons.Rounded.Palette
            }
            Icon(
                imageVector = icon,
                contentDescription = "Cycle theme",
                tint = MaterialTheme.colorScheme.onSurface
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Brand masthead
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.height(126.dp).fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_auth_hero_1796446419450),
                            contentDescription = "Morgan Editorial Banner",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Black.copy(alpha = 0.25f),
                                            Color.Black.copy(alpha = 0.80f)
                                        )
                                    )
                                )
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "MORGAN",
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 1.5.sp
                                    ),
                                    color = Color.White
                                )
                                Text(
                                    text = "Live Chat • World • Ludo Arena",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.82f)
                                )
                            }
                            ScallopedStickerBadge(
                                label = if (activeTab == AuthTab.SIGN_IN) "WELCOME" else "NEW ID",
                                compact = true
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Forced sign-out banner (e.g., kicked by Super Admin)
                if (!forcedSignOutMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .testTag("auth_forced_signout_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = forcedSignOutMessage,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onDismissForcedMessage,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss message",
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Main Auth Card
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Two-option pill switcher: Sign In / Create Account
                        Surface(
                            shape = RoundedCornerShape(16.dp),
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
                                AuthTabPill(
                                    label = "Sign In",
                                    selected = activeTab == AuthTab.SIGN_IN,
                                    enabled = !isSubmitting,
                                    onClick = {
                                        activeTab = AuthTab.SIGN_IN
                                        errorMessage = null
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("auth_tab_sign_in")
                                )
                                AuthTabPill(
                                    label = "Create Account",
                                    selected = activeTab == AuthTab.CREATE_ACCOUNT,
                                    enabled = !isSubmitting,
                                    onClick = {
                                        activeTab = AuthTab.CREATE_ACCOUNT
                                        errorMessage = null
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("auth_tab_create_account")
                                )
                            }
                        }

                        if (!errorMessage.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_error_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = errorMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }

                        AnimatedContent(
                            targetState = activeTab,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "auth_tab_content"
                        ) { tab ->
                            when (tab) {
                                AuthTab.SIGN_IN -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        OutlinedTextField(
                                            value = signInUsername,
                                            onValueChange = {
                                                signInUsername = it
                                                errorMessage = null
                                            },
                                            label = { Text("Username") },
                                            placeholder = { Text("e.g. alex_07") },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.AlternateEmail,
                                                    contentDescription = null
                                                )
                                            },
                                            singleLine = true,
                                            enabled = !isSubmitting,
                                            shape = RoundedCornerShape(16.dp),
                                            colors = fieldColors,
                                            keyboardOptions = KeyboardOptions(
                                                capitalization = KeyboardCapitalization.None,
                                                keyboardType = KeyboardType.Ascii,
                                                imeAction = ImeAction.Next
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("auth_signin_username_input")
                                        )

                                        OutlinedTextField(
                                            value = signInPassword,
                                            onValueChange = {
                                                signInPassword = it
                                                errorMessage = null
                                            },
                                            label = { Text("Password") },
                                            placeholder = { Text("Enter your password") },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.Lock,
                                                    contentDescription = null
                                                )
                                            },
                                            trailingIcon = {
                                                IconButton(
                                                    onClick = { signInPasswordVisible = !signInPasswordVisible }
                                                ) {
                                                    Icon(
                                                        imageVector = if (signInPasswordVisible) {
                                                            Icons.Rounded.VisibilityOff
                                                        } else {
                                                            Icons.Rounded.Visibility
                                                        },
                                                        contentDescription = if (signInPasswordVisible) {
                                                            "Hide password"
                                                        } else {
                                                            "Show password"
                                                        }
                                                    )
                                                }
                                            },
                                            visualTransformation = if (signInPasswordVisible) {
                                                VisualTransformation.None
                                            } else {
                                                PasswordVisualTransformation()
                                            },
                                            singleLine = true,
                                            enabled = !isSubmitting,
                                            shape = RoundedCornerShape(16.dp),
                                            colors = fieldColors,
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Password,
                                                imeAction = ImeAction.Done
                                            ),
                                            keyboardActions = KeyboardActions(
                                                onDone = { submitSignIn() }
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("auth_signin_password_input")
                                        )

                                        Spacer(modifier = Modifier.height(4.dp))

                                        Button(
                                            onClick = { submitSignIn() },
                                            enabled = !isSubmitting &&
                                                signInUsername.isNotBlank() &&
                                                signInPassword.isNotEmpty(),
                                            shape = RoundedCornerShape(16.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(52.dp)
                                                .testTag("auth_signin_submit_button")
                                        ) {
                                            if (isSubmitting) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(20.dp),
                                                    strokeWidth = 2.2.dp,
                                                    color = MaterialTheme.colorScheme.onPrimary
                                                )
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Text("Signing In...", fontWeight = FontWeight.Bold)
                                            } else {
                                                Text("Sign In", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                            }
                                        }
                                    }
                                }

                                AuthTab.CREATE_ACCOUNT -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        OutlinedTextField(
                                            value = signUpUsername,
                                            onValueChange = {
                                                signUpUsername = it
                                                errorMessage = null
                                            },
                                            label = { Text("Username *") },
                                            placeholder = { Text("3–24 letters, numbers, underscores") },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.AlternateEmail,
                                                    contentDescription = null
                                                )
                                            },
                                            supportingText = {
                                                Text(
                                                    text = "Lowercase letters, numbers, or _ (3–24 characters)",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            },
                                            singleLine = true,
                                            enabled = !isSubmitting,
                                            shape = RoundedCornerShape(16.dp),
                                            colors = fieldColors,
                                            keyboardOptions = KeyboardOptions(
                                                capitalization = KeyboardCapitalization.None,
                                                keyboardType = KeyboardType.Ascii,
                                                imeAction = ImeAction.Next
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("auth_signup_username_input")
                                        )

                                        OutlinedTextField(
                                            value = signUpDisplayName,
                                            onValueChange = {
                                                signUpDisplayName = it
                                                errorMessage = null
                                            },
                                            label = { Text("Display Name (Optional)") },
                                            placeholder = { Text("Defaults to your username") },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.Badge,
                                                    contentDescription = null
                                                )
                                            },
                                            singleLine = true,
                                            enabled = !isSubmitting,
                                            shape = RoundedCornerShape(16.dp),
                                            colors = fieldColors,
                                            keyboardOptions = KeyboardOptions(
                                                capitalization = KeyboardCapitalization.Words,
                                                imeAction = ImeAction.Next
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("auth_signup_displayname_input")
                                        )

                                        OutlinedTextField(
                                            value = signUpPassword,
                                            onValueChange = {
                                                signUpPassword = it
                                                errorMessage = null
                                            },
                                            label = { Text("Password *") },
                                            placeholder = { Text("At least ${ChatSchemaConstants.MIN_PASSWORD_LENGTH} characters") },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.Lock,
                                                    contentDescription = null
                                                )
                                            },
                                            trailingIcon = {
                                                IconButton(
                                                    onClick = { signUpPasswordVisible = !signUpPasswordVisible }
                                                ) {
                                                    Icon(
                                                        imageVector = if (signUpPasswordVisible) {
                                                            Icons.Rounded.VisibilityOff
                                                        } else {
                                                            Icons.Rounded.Visibility
                                                        },
                                                        contentDescription = if (signUpPasswordVisible) {
                                                            "Hide password"
                                                        } else {
                                                            "Show password"
                                                        }
                                                    )
                                                }
                                            },
                                            visualTransformation = if (signUpPasswordVisible) {
                                                VisualTransformation.None
                                            } else {
                                                PasswordVisualTransformation()
                                            },
                                            singleLine = true,
                                            enabled = !isSubmitting,
                                            shape = RoundedCornerShape(16.dp),
                                            colors = fieldColors,
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Password,
                                                imeAction = ImeAction.Next
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("auth_signup_password_input")
                                        )

                                        OutlinedTextField(
                                            value = signUpConfirmPassword,
                                            onValueChange = {
                                                signUpConfirmPassword = it
                                                errorMessage = null
                                            },
                                            label = { Text("Confirm Password *") },
                                            placeholder = { Text("Re-enter your password") },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.Lock,
                                                    contentDescription = null
                                                )
                                            },
                                            trailingIcon = {
                                                IconButton(
                                                    onClick = { signUpConfirmVisible = !signUpConfirmVisible }
                                                ) {
                                                    Icon(
                                                        imageVector = if (signUpConfirmVisible) {
                                                            Icons.Rounded.VisibilityOff
                                                        } else {
                                                            Icons.Rounded.Visibility
                                                        },
                                                        contentDescription = if (signUpConfirmVisible) {
                                                            "Hide confirm password"
                                                        } else {
                                                            "Show confirm password"
                                                        }
                                                    )
                                                }
                                            },
                                            visualTransformation = if (signUpConfirmVisible) {
                                                VisualTransformation.None
                                            } else {
                                                PasswordVisualTransformation()
                                            },
                                            singleLine = true,
                                            enabled = !isSubmitting,
                                            isError = signUpConfirmPassword.isNotEmpty() &&
                                                signUpConfirmPassword != signUpPassword,
                                            supportingText = if (signUpConfirmPassword.isNotEmpty() &&
                                                signUpConfirmPassword != signUpPassword
                                            ) {
                                                { Text("Passwords do not match") }
                                            } else null,
                                            shape = RoundedCornerShape(16.dp),
                                            colors = fieldColors,
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Password,
                                                imeAction = ImeAction.Done
                                            ),
                                            keyboardActions = KeyboardActions(
                                                onDone = { submitCreateAccount() }
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("auth_signup_confirm_password_input")
                                        )

                                        Spacer(modifier = Modifier.height(4.dp))

                                        Button(
                                            onClick = { submitCreateAccount() },
                                            enabled = !isSubmitting &&
                                                signUpUsername.isNotBlank() &&
                                                signUpPassword.length >= ChatSchemaConstants.MIN_PASSWORD_LENGTH &&
                                                signUpConfirmPassword == signUpPassword,
                                            shape = RoundedCornerShape(16.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(52.dp)
                                                .testTag("auth_signup_submit_button")
                                        ) {
                                            if (isSubmitting) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(20.dp),
                                                    strokeWidth = 2.2.dp,
                                                    color = MaterialTheme.colorScheme.onPrimary
                                                )
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Text("Creating Account...", fontWeight = FontWeight.Bold)
                                            } else {
                                                Text("Create Account", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Complete your email, phone, and profile details anytime in the Account tab after signing in.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun AuthTabPill(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                ),
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}
