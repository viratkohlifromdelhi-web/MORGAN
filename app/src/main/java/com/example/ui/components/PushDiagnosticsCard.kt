package com.example.ui.components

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.FeedbackManager
import com.example.data.PermissionHelper
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.GeistSansFontFamily
import com.example.ui.theme.nothingTokensFor
import com.example.data.PushDiagnosticsStore
import com.example.data.PushDispatcher
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/**
 * Compact live "Notifications & Push Health" diagnostics card embedded in both
 * Profile Settings and the Super Admin Controls tab.
 *
 * Displays live permission/battery states, FCM token sync status + Refresh,
 * last `send-push` HTTP code & response, last incoming FCM wake & double-tick result,
 * and a 1-tap "Send Test Push to Myself" button.
 */
@Composable
fun PushDiagnosticsCard(
    uid: String,
    displayName: String,
    onOpenStartupPermissions: () -> Unit,
    onFeedback: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val colors = MorganTheme.colors

    LaunchedEffect(context) {
        PushDiagnosticsStore.refresh(context)
    }

    val diag by PushDiagnosticsStore.snapshot.collectAsStateWithLifecycle()

    var notifAllowed by remember(context) { mutableStateOf(PermissionHelper.isNotificationAllowed(context)) }
    var batteryUnrestricted by remember(context) { mutableStateOf(PermissionHelper.isBatteryUnrestricted(context)) }
    var isRefreshingToken by remember { mutableStateOf(false) }
    var isSendingTestPush by remember { mutableStateOf(false) }
    var testPushStatusLine by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifAllowed = PermissionHelper.isNotificationAllowed(context)
                batteryUnrestricted = PermissionHelper.isBatteryUnrestricted(context)
                PushDiagnosticsStore.refresh(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val allPermsReady = notifAllowed && batteryUnrestricted
    val tokenPreview = remember(diag.fcmToken) {
        val t = diag.fcmToken.trim()
        when {
            t.isBlank() -> "Missing — tap Refresh Token"
            t.length <= 20 -> t
            else -> "${t.take(10)}…${t.takeLast(8)}"
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.65f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("push_diagnostics_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Card Title + Overall Health Badge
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
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(colors.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Notifications & Push Health",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "FCM delivery, double-ticks & permissions",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = if (allPermsReady) colors.secondary.copy(alpha = 0.16f) else colors.primaryContainer
                ) {
                    Text(
                        text = if (allPermsReady) "All Set ✓" else "Action Needed",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp
                        ),
                        color = if (allPermsReady) colors.secondary else colors.primary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            HorizontalDivider(color = colors.hairline.copy(alpha = 0.55f))

            // 1. Background & Battery Permissions Setup Sheet Shortcut
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surfaceElevated)
                    .clickable {
                        FeedbackManager.playUiTap()
                        onOpenStartupPermissions()
                    }
                    .padding(horizontal = 12.dp, vertical = 11.dp)
                    .testTag("push_diag_open_startup_perms"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = if (allPermsReady) colors.secondary else colors.primary,
                    modifier = Modifier.size(19.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Background & Battery Permissions",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Alerts: ${if (notifAllowed) "Granted" else "Denied"} • Battery: ${if (batteryUnrestricted) "Unrestricted" else "Restricted"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
                Text(
                    text = if (allPermsReady) "Review" else "Fix",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.primary
                )
            }

            // Quick 1-tap direct fix buttons if either is missing
            if (!notifAllowed || !batteryUnrestricted) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!notifAllowed) {
                        OutlinedButton(
                            onClick = {
                                FeedbackManager.playUiTap()
                                PermissionHelper.openNotificationSettings(context)
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("push_diag_allow_notif_btn")
                        ) {
                            Text("Allow Alerts", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (!batteryUnrestricted) {
                        OutlinedButton(
                            onClick = {
                                FeedbackManager.playUiTap()
                                PermissionHelper.requestBatteryUnrestricted(context)
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("push_diag_allow_battery_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BatteryChargingFull,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Unrestricted Battery", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            // 2. Live Diagnostic Status Lines
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surfaceElevated.copy(alpha = 0.72f))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DiagLine(
                    icon = Icons.Rounded.VpnKey,
                    label = "FCM Token",
                    value = "$tokenPreview (${diag.lastTokenSyncStatus})",
                    mono = true
                )
                val outgoingSummary = when {
                    diag.lastPushAt <= 0L -> "No outgoing push recorded yet"
                    diag.lastPushHttpCode in 200..299 -> {
                        val resp = diag.lastPushResponse.ifBlank { "OK" }.take(200)
                        "HTTP ${diag.lastPushHttpCode} • ${formatAgo(diag.lastPushAt)} • $resp"
                    }
                    else -> {
                        val err = diag.lastPushError.ifBlank { diag.lastPushResponse }.ifBlank { "Failed" }.take(320)
                        "HTTP ${diag.lastPushHttpCode} • ${formatAgo(diag.lastPushAt)} • $err"
                    }
                }
                DiagLine(
                    icon = Icons.AutoMirrored.Rounded.Send,
                    label = "Last Outgoing Push",
                    value = outgoingSummary,
                    accent = when {
                        diag.lastPushAt <= 0L -> null
                        diag.lastPushHttpCode in 200..299 -> colors.secondary
                        else -> colors.danger
                    }
                )
                val incomingSummary = if (diag.lastFcmReceivedAt <= 0L) {
                    "No incoming FCM wake recorded yet"
                } else {
                    val tick = diag.lastDoubleTickResult.ifBlank { "pending" }
                    "FCM ${diag.lastFcmType.ifBlank { "msg" }} ${formatAgo(diag.lastFcmReceivedAt)} • ✓✓ $tick"
                }
                DiagLine(
                    icon = Icons.Rounded.DoneAll,
                    label = "Last Incoming FCM & ✓✓",
                    value = incomingSummary,
                    accent = when {
                        diag.lastDoubleTickResult.startsWith("OK") -> colors.secondary
                        diag.lastDoubleTickResult.isNotBlank() -> colors.accentGold
                        else -> null
                    }
                )
            }

            if (!testPushStatusLine.isNullOrBlank()) {
                Text(
                    text = testPushStatusLine.orEmpty(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = GeistMonoFontFamily,
                        fontFeatureSettings = "tnum"
                    ),
                    color = colors.textSecondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceElevated)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }

            // 3. Action Buttons: Refresh Token + 1-Tap Send Test Push to Myself
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        if (isRefreshingToken || uid.isBlank()) return@OutlinedButton
                        FeedbackManager.playUiTap()
                        isRefreshingToken = true
                        scope.launch {
                            val res = PushDispatcher.refreshFcmTokenNow(context, uid)
                            isRefreshingToken = false
                            res.onSuccess {
                                onFeedback("FCM token refreshed & synced")
                            }.onFailure { err ->
                                onFeedback("Token refresh failed: ${err.localizedMessage ?: "unknown"}")
                            }
                        }
                    },
                    enabled = !isRefreshingToken && !isSendingTestPush && uid.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("push_diag_refresh_token_btn")
                ) {
                    if (isRefreshingToken) {
                        NothingMatrixLoader(
                            sizeDp = 16.dp,
                            tokens = nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Refresh", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }

                Button(
                    onClick = {
                        if (isSendingTestPush || uid.isBlank()) return@Button
                        FeedbackManager.playUiTap()
                        isSendingTestPush = true
                        testPushStatusLine = "Calling send-push for your device..."
                        scope.launch {
                            val res = PushDispatcher.sendTestPushToSelf(
                                context = context,
                                uid = uid,
                                displayName = displayName.ifBlank { "Morgan Push Test" }
                            )
                            isSendingTestPush = false
                            testPushStatusLine = if (res.isSuccess) {
                                "HTTP ${res.httpCode} OK — ${res.responseBody.ifBlank { "Dispatched" }.take(240)}"
                            } else {
                                "HTTP ${res.httpCode} FAILED — ${res.error.ifBlank { res.responseBody }.take(320)}"
                            }
                            onFeedback(
                                if (res.isSuccess) "Test push sent (HTTP ${res.httpCode})"
                                else "Test push failed (HTTP ${res.httpCode})"
                            )
                        }
                    },
                    enabled = !isSendingTestPush && !isRefreshingToken && uid.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("push_diag_send_test_btn")
                ) {
                    if (isSendingTestPush) {
                        NothingMatrixLoader(
                            sizeDp = 16.dp,
                            tokens = nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode).copy(
                                nothingRed = colors.onPrimary,
                                dotMatrixActive = colors.onPrimary,
                                dotMatrixInactive = colors.onPrimary.copy(alpha = 0.25f)
                            )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sending...", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Send Test Push",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagLine(
    icon: ImageVector,
    label: String,
    value: String,
    mono: Boolean = false,
    accent: Color? = null
) {
    val colors = MorganTheme.colors
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent ?: colors.textSecondary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(14.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.5.sp
                ),
                color = colors.textSecondary
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = if (mono) GeistMonoFontFamily else GeistSansFontFamily,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    fontFeatureSettings = if (mono) "tnum" else null
                ),
                color = accent ?: colors.textPrimary,
                maxLines = 10,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatAgo(tsMs: Long): String {
    if (tsMs <= 0L) return "never"
    val diff = (System.currentTimeMillis() - tsMs).coerceAtLeast(0L)
    return when {
        diff < 60_000L -> "${TimeUnit.MILLISECONDS.toSeconds(diff)}s ago"
        diff < 3_600_000L -> "${TimeUnit.MILLISECONDS.toMinutes(diff)}m ago"
        diff < 86_400_000L -> "${TimeUnit.MILLISECONDS.toHours(diff)}h ago"
        else -> "${TimeUnit.MILLISECONDS.toDays(diff)}d ago"
    }
}
