package com.example.ui

import com.example.ui.theme.morganArrival
import com.example.ui.theme.morganEngraving
import com.example.ui.theme.morganHorizon
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AuthOutcome
import com.example.data.ChatSchemaConstants
import com.example.data.FeedbackManager
import com.example.data.FirebaseProvider
import com.example.data.UserIdAuthService
import com.example.ui.components.MorganLogoBadge
import com.example.ui.components.MorganPillButton
import com.example.ui.components.MorganTonalTextField
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.nothingHardwareDotGrid
import kotlinx.coroutines.launch

private enum class AuthTab {
    SIGN_IN,
    CREATE_ACCOUNT
}

@Composable
fun AuthScreen(
    forcedSignOutMessage: String? = null,
    onDismissForcedMessage: () -> Unit = {},
    remoteLogoutNotice: String? = null,
    onDismissRemoteLogoutNotice: () -> Unit = {},
    onAuthSuccess: (uid: String, isNewSignup: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val colors = MorganTheme.colors

    var activeTab by rememberSaveable { mutableStateOf(AuthTab.SIGN_IN) }

    // Sign In state
    var signInUsername by rememberSaveable { mutableStateOf("") }
    var signInPassword by androidx.compose.runtime.remember { mutableStateOf("") }
    var signInPasswordVisible by androidx.compose.runtime.remember { mutableStateOf(false) }

    // Create Account state
    var signUpUsername by rememberSaveable { mutableStateOf("") }
    var signUpDisplayName by rememberSaveable { mutableStateOf("") }
    var signUpPassword by androidx.compose.runtime.remember { mutableStateOf("") }
    var signUpConfirmPassword by androidx.compose.runtime.remember { mutableStateOf("") }
    var signUpPasswordVisible by androidx.compose.runtime.remember { mutableStateOf(false) }
    var signUpConfirmVisible by androidx.compose.runtime.remember { mutableStateOf(false) }

    var isSubmitting by androidx.compose.runtime.remember { mutableStateOf(false) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }

    fun submitSignIn() {
        if (isSubmitting) return
        focusManager.clearFocus()
        errorMessage = null
        onDismissForcedMessage()
        onDismissRemoteLogoutNotice()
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
        onDismissRemoteLogoutNotice()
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

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .then(
                if (colors.isNothing) {
                    Modifier.nothingHardwareDotGrid(
                        color = com.example.ui.theme.nothingTokensFor(colors.isDark).dotGridColor
                    )
                } else Modifier
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("auth_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        com.example.ui.theme.MorganTabHeaderBackdrop(
            height = 230.dp,
            alignDoomExtremeRight = true
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 460.dp).morganArrival()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // Top bar: Real Morgan adaptive app icon badge on left
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MorganLogoBadge(size = 44.dp, cornerRadius = 12.dp)
                    Text(
                        text = "MORGAN",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = if (colors.isNothing) com.example.ui.theme.DotoDisplayFontFamily else DisplayFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = if (colors.isNothing) 2.2.sp else 1.8.sp
                        ),
                        color = if (colors.isNothing) colors.textPrimary else colors.textSecondary
                    )
                    if (colors.isNothing) {
                        com.example.ui.theme.NothingWordmarkDot(sizeDp = 6.dp)
                    }
                }
            }

            // Editorial top-left heading anchor (zero centered AI card bloat)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (activeTab == AuthTab.SIGN_IN) {
                        "Welcome back\nto Morgan."
                    } else {
                        "Create your\nMorgan account"
                    },
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontFamily = if (colors.isNothing) com.example.ui.theme.DotoDisplayFontFamily else com.example.ui.theme.MorganEditorial,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (colors.isNothing) 30.sp else 32.sp,
                        lineHeight = if (colors.isNothing) 36.sp else 38.sp,
                        letterSpacing = if (colors.isNothing) 0.8.sp else (-0.7).sp
                    ),
                    color = colors.textPrimary
                )
                Text(
                    text = if (activeTab == AuthTab.SIGN_IN) {
                        "Pick up where you left off."
                    } else {
                        "Choose a username your friends will recognize."
                    },
                    style = if (colors.isNothing) com.example.ui.theme.NothingTextStyles.SansBody else MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }

            // Forced sign-out notice (e.g., removed by admin)
            if (!forcedSignOutMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.dangerContainer,
                    modifier = Modifier
                        .fillMaxWidth()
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
                            tint = colors.danger,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = forcedSignOutMessage,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onDismissForcedMessage
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss message",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Remote logout notice banner (when this session was ended from another device)
            if (!remoteLogoutNotice.isNullOrBlank()) {
                val nothingTokens = com.example.ui.theme.nothingTokensFor(isDark = colors.isDark)
                val noticeBg = if (colors.isNothing) nothingTokens.surfaceCard else colors.surfaceElevated
                val noticeBorder = if (colors.isNothing) nothingTokens.nothingRed.copy(alpha = 0.45f) else colors.danger.copy(alpha = 0.4f)
                val noticeAccent = if (colors.isNothing) nothingTokens.nothingRedText else colors.danger
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = noticeBg,
                    border = androidx.compose.foundation.BorderStroke(1.dp, noticeBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_remote_logout_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(noticeAccent)
                        )
                        Text(
                            text = remoteLogoutNotice,
                            style = if (colors.isNothing) {
                                com.example.ui.theme.NothingTextStyles.MonoMeta.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            } else {
                                MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
                            },
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onDismissRemoteLogoutNotice,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss logout notice",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Smooth borderless sliding segmented pill switcher
            Surface(
                shape = CircleShape,
                color = colors.surfaceElevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AuthSegmentedOption(
                        label = "Sign In",
                        selected = activeTab == AuthTab.SIGN_IN,
                        enabled = !isSubmitting,
                        onClick = {
                            if (activeTab != AuthTab.SIGN_IN) {
                                FeedbackManager.playUiTap()
                                activeTab = AuthTab.SIGN_IN
                                errorMessage = null
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("auth_tab_sign_in")
                    )
                    AuthSegmentedOption(
                        label = "Create Account",
                        selected = activeTab == AuthTab.CREATE_ACCOUNT,
                        enabled = !isSubmitting,
                        onClick = {
                            if (activeTab != AuthTab.CREATE_ACCOUNT) {
                                FeedbackManager.playUiTap()
                                activeTab = AuthTab.CREATE_ACCOUNT
                                errorMessage = null
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("auth_tab_create_account")
                    )
                }
            }

            // Inline warm error banner
            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.dangerContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = colors.danger,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = colors.textPrimary
                        )
                    }
                }
            }

            // Form fields directly on canvas (no boxy card-in-card borders)
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "auth_tab_content"
            ) { tab ->
                when (tab) {
                    AuthTab.SIGN_IN -> {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            MorganTonalTextField(
                                value = signInUsername,
                                onValueChange = {
                                    signInUsername = it
                                    errorMessage = null
                                },
                                label = "Username",
                                placeholder = "e.g. alex_07",
                                leadingIcon = Icons.Rounded.AlternateEmail,
                                enabled = !isSubmitting,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.None,
                                    keyboardType = KeyboardType.Ascii,
                                    imeAction = ImeAction.Next
                                ),
                                modifier = Modifier.testTag("auth_signin_username_input")
                            )

                            MorganTonalTextField(
                                value = signInPassword,
                                onValueChange = {
                                    signInPassword = it
                                    errorMessage = null
                                },
                                label = "Password",
                                placeholder = "Enter your password",
                                leadingIcon = Icons.Rounded.Lock,
                                trailingContent = {
                                    IconButton(
                                        onClick = { signInPasswordVisible = !signInPasswordVisible }
                                    ) {
                                        Icon(
                                            imageVector = if (signInPasswordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = if (signInPasswordVisible) "Hide password" else "Show password",
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                },
                                visualTransformation = if (signInPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                enabled = !isSubmitting,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(onDone = { submitSignIn() }),
                                modifier = Modifier.testTag("auth_signin_password_input")
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            MorganPillButton(
                                text = if (isSubmitting) "Signing In…" else "Sign In",
                                onClick = { submitSignIn() },
                                isLoading = isSubmitting,
                                enabled = !isSubmitting &&
                                    signInUsername.isNotBlank() &&
                                    signInPassword.isNotEmpty(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_signin_submit_button")
                            )
                        }
                    }

                    AuthTab.CREATE_ACCOUNT -> {
                        val confirmMismatch = signUpConfirmPassword.isNotEmpty() &&
                            signUpConfirmPassword != signUpPassword
                        Column(verticalArrangement = Arrangement.spacedBy(15.dp)) {
                            MorganTonalTextField(
                                value = signUpUsername,
                                onValueChange = {
                                    signUpUsername = it
                                    errorMessage = null
                                },
                                label = "Username *",
                                placeholder = "3–24 letters, numbers, underscores",
                                supportingText = "Lowercase letters, numbers, or _ (3–24 characters)",
                                leadingIcon = Icons.Rounded.AlternateEmail,
                                enabled = !isSubmitting,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.None,
                                    keyboardType = KeyboardType.Ascii,
                                    imeAction = ImeAction.Next
                                ),
                                modifier = Modifier.testTag("auth_signup_username_input")
                            )

                            MorganTonalTextField(
                                value = signUpDisplayName,
                                onValueChange = {
                                    signUpDisplayName = it
                                    errorMessage = null
                                },
                                label = "Display Name (Optional)",
                                placeholder = "How friends see you",
                                leadingIcon = Icons.Rounded.Badge,
                                enabled = !isSubmitting,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Words,
                                    imeAction = ImeAction.Next
                                ),
                                modifier = Modifier.testTag("auth_signup_displayname_input")
                            )

                            MorganTonalTextField(
                                value = signUpPassword,
                                onValueChange = {
                                    signUpPassword = it
                                    errorMessage = null
                                },
                                label = "Password *",
                                placeholder = "At least ${ChatSchemaConstants.MIN_PASSWORD_LENGTH} characters",
                                leadingIcon = Icons.Rounded.Lock,
                                trailingContent = {
                                    IconButton(
                                        onClick = { signUpPasswordVisible = !signUpPasswordVisible }
                                    ) {
                                        Icon(
                                            imageVector = if (signUpPasswordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = if (signUpPasswordVisible) "Hide password" else "Show password",
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                },
                                visualTransformation = if (signUpPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                enabled = !isSubmitting,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Next
                                ),
                                modifier = Modifier.testTag("auth_signup_password_input")
                            )

                            MorganTonalTextField(
                                value = signUpConfirmPassword,
                                onValueChange = {
                                    signUpConfirmPassword = it
                                    errorMessage = null
                                },
                                label = "Confirm Password *",
                                placeholder = "Re-enter your password",
                                errorText = if (confirmMismatch) "Passwords do not match" else null,
                                leadingIcon = Icons.Rounded.Lock,
                                trailingContent = {
                                    IconButton(
                                        onClick = { signUpConfirmVisible = !signUpConfirmVisible }
                                    ) {
                                        Icon(
                                            imageVector = if (signUpConfirmVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = if (signUpConfirmVisible) "Hide confirm password" else "Show confirm password",
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                },
                                visualTransformation = if (signUpConfirmVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                enabled = !isSubmitting,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(onDone = { submitCreateAccount() }),
                                modifier = Modifier.testTag("auth_signup_confirm_password_input")
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            MorganPillButton(
                                text = if (isSubmitting) "Creating Account…" else "Create Account",
                                onClick = { submitCreateAccount() },
                                isLoading = isSubmitting,
                                enabled = !isSubmitting &&
                                    signUpUsername.isNotBlank() &&
                                    signUpPassword.length >= ChatSchemaConstants.MIN_PASSWORD_LENGTH &&
                                    signUpConfirmPassword == signUpPassword,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_signup_submit_button")
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Phone and email are optional — you can add them anytime in Profile after signing in.",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun AuthSegmentedOption(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val bg by animateColorAsState(
        targetValue = if (selected) colors.primary else Color.Transparent,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "auth_seg_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) colors.onPrimary else colors.textSecondary,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "auth_seg_fg"
    )
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (colors.isNothing) label.uppercase() else label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = if (colors.isNothing) com.example.ui.theme.GeistMonoFontFamily else DisplayFontFamily,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                letterSpacing = if (colors.isNothing) 1.0.sp else 0.sp
            ),
            color = fg
        )
    }
}
