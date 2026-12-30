package com.example.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.ChatSchemaConstants
import com.example.data.FeedbackManager
import com.example.ui.components.MorganPillButton
import com.example.ui.components.MorganTonalCard
import com.example.ui.components.MorganTonalTextField
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.morganDisplayFont
import com.example.ui.theme.withTabularDigits
import java.util.Calendar
import java.util.Locale

@Composable
internal fun SectionLabel(text: String) {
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
internal fun InsetHairlineDivider() {
    HorizontalDivider(
        color = MorganTheme.colors.hairline,
        thickness = 0.6.dp,
        modifier = Modifier.padding(start = 62.dp, end = 16.dp)
    )
}

@Composable
internal fun SettingsSquircleIcon(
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
internal fun ProfileMetricTile(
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
                    fontFamily = morganDisplayFont(),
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
internal fun AppearancePillCard(
    title: String,
    subtitle: String,
    swatchBg: Color,
    swatchAccent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    swatchSurface: Color = swatchBg,
    swatchSecondary: Color = swatchAccent
) {
    val colors = MorganTheme.colors
    val cardShape = RoundedCornerShape(if (colors.isNothing) 14.dp else 20.dp)
    val cardBorder = when {
        selected -> BorderStroke(1.5.dp, swatchAccent.copy(alpha = 0.85f))
        colors.isNothing -> BorderStroke(1.dp, colors.hairline)
        else -> BorderStroke(0.75.dp, colors.hairline.copy(alpha = 0.55f))
    }
    Surface(
        onClick = onClick,
        shape = cardShape,
        color = colors.surface,
        border = cardBorder,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .background(
                    if (selected) {
                        Brush.linearGradient(
                            colors = listOf(
                                swatchAccent.copy(alpha = if (colors.isDark) 0.18f else 0.14f),
                                swatchSecondary.copy(alpha = if (colors.isDark) 0.08f else 0.06f),
                                colors.surface
                            )
                        )
                    } else {
                        Brush.linearGradient(
                            colors = listOf(
                                swatchAccent.copy(alpha = if (colors.isDark) 0.06f else 0.04f),
                                colors.surface
                            )
                        )
                    }
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .width(76.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .border(1.dp, colors.hairline.copy(alpha = 0.85f), RoundedCornerShape(999.dp))
                ) {
                    Box(modifier = Modifier.weight(1f).height(14.dp).background(swatchBg))
                    Box(modifier = Modifier.weight(1f).height(14.dp).background(swatchSurface))
                    Box(modifier = Modifier.weight(1f).height(14.dp).background(swatchAccent))
                    Box(modifier = Modifier.weight(1f).height(14.dp).background(swatchSecondary))
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Active theme",
                        tint = swatchAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = morganDisplayFont(),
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
internal fun SettingsActionRow(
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
internal fun SettingsDisclosureRow(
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
internal fun SettingsSwitchRow(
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
        val isNothingLight = colors.isNothing && !colors.isDark
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = if (colors.isNothing) Color.White else colors.onPrimary,
                checkedTrackColor = if (colors.isNothing) com.example.ui.theme.NothingSignalRed else colors.primary,
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = if (isNothingLight) Color.White else colors.textSecondary,
                uncheckedTrackColor = if (isNothingLight) Color(0xFFDCDCD4) else colors.surfaceSubtle,
                uncheckedBorderColor = if (isNothingLight) Color(0xFF767670) else colors.hairline
            ),
            modifier = Modifier.testTag(switchTag)
        )
    }
}

@Composable
internal fun PrivateDetailRow(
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
internal fun UpdatePasswordDialog(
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
                                    fontFamily = morganDisplayFont(),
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
                        height = 48.dp,
                        modifier = Modifier.testTag("update_password_save_button")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AccountSetupDialog(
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
                                    fontFamily = morganDisplayFont(),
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
                    label = "Email Address (Optional)",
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
                    label = "Phone Number (Optional)",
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
                        height = 48.dp,
                        modifier = Modifier.testTag("account_setup_save_button")
                    )
                }
            }
        }
    }
}

@Composable
internal fun HeaderArtworkChip(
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
