package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.FeedbackManager
import com.example.data.PermissionHelper
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme

private tailrec fun Context.findActivityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
}

/**
 * Editorial Espresso Dark / Oat Paper Light bottom sheet guiding the user through
 * Morgan's required permissions: Notifications, Microphone (`RECORD_AUDIO`), Camera (`CAMERA`),
 * Unrestricted Battery, and OEM Autostart — with 1-tap `RequestMultiplePermissions()` batching,
 * permanent-denial App Settings fallback, and live `Lifecycle.Event.ON_RESUME` status sync.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StartupPermissionsSheet(
    onDismiss: () -> Unit,
    onMaybeLater: () -> Unit = onDismiss
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivityOrNull() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = MorganTheme.colors

    val oemInfo = remember(context) { PermissionHelper.detectOemAutostartInfo(context) }

    var notifAllowed by remember(context) { mutableStateOf(PermissionHelper.isNotificationAllowed(context)) }
    var micGranted by remember(context) { mutableStateOf(PermissionHelper.isMicGranted(context)) }
    var cameraGranted by remember(context) { mutableStateOf(PermissionHelper.isCameraGranted(context)) }
    var batteryUnrestricted by remember(context) { mutableStateOf(PermissionHelper.isBatteryUnrestricted(context)) }
    var oemChecked by remember(context) { mutableStateOf(PermissionHelper.isOemAutostartChecked(context)) }

    fun refreshAll(playTickOnUpgrade: Boolean) {
        val nextNotif = PermissionHelper.isNotificationAllowed(context)
        val nextMic = PermissionHelper.isMicGranted(context)
        val nextCamera = PermissionHelper.isCameraGranted(context)
        val nextBattery = PermissionHelper.isBatteryUnrestricted(context)
        val upgraded = (nextNotif && !notifAllowed) ||
            (nextMic && !micGranted) ||
            (nextCamera && !cameraGranted) ||
            (nextBattery && !batteryUnrestricted)
        notifAllowed = nextNotif
        micGranted = nextMic
        cameraGranted = nextCamera
        batteryUnrestricted = nextBattery
        oemChecked = PermissionHelper.isOemAutostartChecked(context)
        if (playTickOnUpgrade && upgraded) {
            FeedbackManager.playUiTap()
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshAll(playTickOnUpgrade = true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val multiplePermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.containsKey(Manifest.permission.POST_NOTIFICATIONS)) {
            PermissionHelper.markNotificationRuntimePrompted(context)
        }
        if (results.containsKey(Manifest.permission.RECORD_AUDIO)) {
            PermissionHelper.markMicRuntimePrompted(context)
        }
        if (results.containsKey(Manifest.permission.CAMERA)) {
            PermissionHelper.markCameraRuntimePrompted(context)
        }
        refreshAll(playTickOnUpgrade = true)
    }

    val singleNotifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        PermissionHelper.markNotificationRuntimePrompted(context)
        refreshAll(playTickOnUpgrade = true)
        if (!granted && !PermissionHelper.isNotificationAllowed(context)) {
            PermissionHelper.openNotificationSettings(context)
        }
    }

    val singleMicLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        PermissionHelper.markMicRuntimePrompted(context)
        refreshAll(playTickOnUpgrade = true)
        if (!granted && PermissionHelper.isPermanentlyDenied(activity, context, Manifest.permission.RECORD_AUDIO)) {
            PermissionHelper.openAppDetailsSettings(context)
        }
    }

    val singleCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        PermissionHelper.markCameraRuntimePrompted(context)
        refreshAll(playTickOnUpgrade = true)
        if (!granted && PermissionHelper.isPermanentlyDenied(activity, context, Manifest.permission.CAMERA)) {
            PermissionHelper.openAppDetailsSettings(context)
        }
    }

    val triggerNotificationsFlow = {
        FeedbackManager.playUiTap()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !PermissionHelper.isPermanentlyDenied(activity, context, Manifest.permission.POST_NOTIFICATIONS) &&
            !PermissionHelper.hasPromptedNotificationRuntimeOnce(context)
        ) {
            PermissionHelper.markNotificationRuntimePrompted(context)
            singleNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            PermissionHelper.openNotificationSettings(context)
        }
    }

    val triggerMicFlow = {
        FeedbackManager.playUiTap()
        if (PermissionHelper.isPermanentlyDenied(activity, context, Manifest.permission.RECORD_AUDIO)) {
            PermissionHelper.openAppDetailsSettings(context)
        } else {
            PermissionHelper.markMicRuntimePrompted(context)
            singleMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val triggerCameraFlow = {
        FeedbackManager.playUiTap()
        if (PermissionHelper.isPermanentlyDenied(activity, context, Manifest.permission.CAMERA)) {
            PermissionHelper.openAppDetailsSettings(context)
        } else {
            PermissionHelper.markCameraRuntimePrompted(context)
            singleCameraLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val triggerBatteryFlow = {
        FeedbackManager.playUiTap()
        PermissionHelper.requestBatteryUnrestricted(context)
    }

    val triggerOemAutostartFlow = {
        FeedbackManager.playUiTap()
        PermissionHelper.markOemAutostartChecked(context)
        oemChecked = true
        oemInfo?.let { info ->
            runCatching { context.startActivity(info.launchIntent) }
                .onFailure { PermissionHelper.openAppDetailsSettings(context) }
        }
    }

    val triggerGrantAllRequired = {
        FeedbackManager.playUiTap()
        val missingRuntime = PermissionHelper.missingRequiredRuntimePermissions(context)
        if (missingRuntime.isNotEmpty()) {
            val requestable = missingRuntime.filterNot { perm ->
                PermissionHelper.isPermanentlyDenied(activity, context, perm)
            }
            if (requestable.isNotEmpty()) {
                if (Manifest.permission.POST_NOTIFICATIONS in requestable) {
                    PermissionHelper.markNotificationRuntimePrompted(context)
                }
                if (Manifest.permission.RECORD_AUDIO in requestable) {
                    PermissionHelper.markMicRuntimePrompted(context)
                }
                if (Manifest.permission.CAMERA in requestable) {
                    PermissionHelper.markCameraRuntimePrompted(context)
                }
                multiplePermissionsLauncher.launch(requestable.toTypedArray())
            } else {
                // All missing runtime permissions were permanently denied -> jump straight to App Settings
                PermissionHelper.openAppDetailsSettings(context)
            }
        } else if (!notifAllowed) {
            PermissionHelper.openNotificationSettings(context)
        } else if (!batteryUnrestricted) {
            triggerBatteryFlow()
        } else {
            PermissionHelper.markStartupPermissionsDismissed(context)
            onDismiss()
        }
    }

    val allRequiredRuntimeGranted = notifAllowed && micGranted && cameraGranted
    val allCoreReady = allRequiredRuntimeGranted && batteryUnrestricted

    ModalBottomSheet(
        onDismissRequest = onMaybeLater,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("startup_permissions_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header with Terracotta Shield Emblem
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.primaryContainer,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Required Permissions",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 21.sp
                        ),
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Enable alerts, microphone, and camera for full Morgan chat & voice",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // 1. Notifications (Required)
            PermissionChecklistCard(
                icon = Icons.Rounded.NotificationsActive,
                iconTint = colors.primary,
                title = "Notifications",
                subtitle = if (notifAllowed) {
                    "Heads-up alerts, quick reply & lock-screen badges active"
                } else {
                    "Show instant message banners & quick-reply actions"
                },
                tagLabel = "Required",
                granted = notifAllowed,
                actionLabel = "Allow",
                onClick = { if (!notifAllowed) triggerNotificationsFlow() else PermissionHelper.openNotificationSettings(context) },
                testTag = "perm_row_notifications"
            )

            // 2. Microphone (Required)
            PermissionChecklistCard(
                icon = Icons.Rounded.Mic,
                iconTint = colors.primary,
                title = "Microphone",
                subtitle = if (micGranted) {
                    "Granted — ready for Live Voice Chat, Voice Notes & Truth/Dare VNs"
                } else {
                    "Required for Live Voice Chat, Voice Notes & Truth/Dare VNs"
                },
                tagLabel = "Required",
                granted = micGranted,
                actionLabel = "Allow",
                onClick = { if (!micGranted) triggerMicFlow() else PermissionHelper.openAppDetailsSettings(context) },
                testTag = "perm_row_microphone"
            )

            // 3. Camera (Required)
            PermissionChecklistCard(
                icon = Icons.Rounded.CameraAlt,
                iconTint = colors.primary,
                title = "Camera",
                subtitle = if (cameraGranted) {
                    "Granted — ready for direct in-chat Camera Photos & Videos"
                } else {
                    "Required for direct in-chat Camera Photos & Videos"
                },
                tagLabel = "Required",
                granted = cameraGranted,
                actionLabel = "Allow",
                onClick = { if (!cameraGranted) triggerCameraFlow() else PermissionHelper.openAppDetailsSettings(context) },
                testTag = "perm_row_camera"
            )

            // 4. Battery: No Restrictions
            PermissionChecklistCard(
                icon = Icons.Rounded.BatteryChargingFull,
                iconTint = colors.secondary,
                title = "Battery: No Restrictions",
                subtitle = if (batteryUnrestricted) {
                    "Unrestricted — zero Doze throttling for ✓✓ delivery ticks"
                } else {
                    "Prevents Android from freezing background message delivery"
                },
                tagLabel = "Recommended",
                granted = batteryUnrestricted,
                actionLabel = "Allow",
                onClick = { triggerBatteryFlow() },
                testTag = "perm_row_battery"
            )

            // 5. OEM Autostart (Only on Xiaomi/Redmi/Poco, Vivo/iQOO, Oppo/Realme, OnePlus, Samsung)
            if (oemInfo != null) {
                PermissionChecklistCard(
                    icon = Icons.Rounded.Bolt,
                    iconTint = colors.accentGold,
                    title = "Background Autostart (${oemInfo.brandLabel})",
                    subtitle = oemInfo.hint,
                    tagLabel = "Recommended",
                    granted = oemChecked,
                    actionLabel = "Open",
                    onClick = { triggerOemAutostartFlow() },
                    testTag = "perm_row_oem_autostart"
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 1-Tap Primary CTA: Grant Required Permissions -> All Set — Enter Morgan
            Button(
                onClick = triggerGrantAllRequired,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (allCoreReady) colors.secondary else colors.primary,
                    contentColor = if (allCoreReady) Color.White else colors.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("startup_perms_primary_cta")
            ) {
                Text(
                    text = when {
                        allCoreReady -> "All Set — Enter Morgan"
                        !allRequiredRuntimeGranted -> "Grant Required Permissions"
                        else -> "Allow Unrestricted Battery"
                    },
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            if (!allCoreReady) {
                TextButton(
                    onClick = {
                        FeedbackManager.playUiTap()
                        PermissionHelper.markStartupPermissionsDismissed(context)
                        onMaybeLater()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("startup_perms_maybe_later")
                ) {
                    Text(
                        text = "Maybe Later",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionChecklistCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    tagLabel: String,
    granted: Boolean,
    actionLabel: String,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = MorganTheme.colors
    val borderColor by animateColorAsState(
        targetValue = if (granted) colors.secondary.copy(alpha = 0.45f) else colors.hairline.copy(alpha = 0.65f),
        label = "perm_row_border"
    )
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background((if (granted) colors.secondary else iconTint).copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (granted) colors.secondary else iconTint,
                    modifier = Modifier.size(21.dp)
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .wrapContentHeight(),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 14.5.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = CircleShape,
                        color = if (granted) {
                            colors.secondary.copy(alpha = 0.16f)
                        } else {
                            colors.primaryContainer.copy(alpha = 0.65f)
                        }
                    ) {
                        Text(
                            text = if (granted) "Granted ✓" else tagLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = if (granted) colors.secondary else colors.primary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    ),
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (granted) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Granted",
                    tint = colors.secondary,
                    modifier = Modifier.size(24.dp)
                )
            } else {
                Surface(
                    shape = CircleShape,
                    color = colors.primaryContainer
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.primary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}
