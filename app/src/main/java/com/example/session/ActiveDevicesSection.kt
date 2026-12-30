package com.example.session

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.FeedbackManager
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.GeistSansFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.NothingMotion
import com.example.ui.theme.NothingTextStyles
import com.example.ui.theme.nothingTokensFor
import kotlinx.coroutines.launch

@Composable
fun ActiveDevicesSection(
    uid: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(isDark = colors.isDark)

    val cardBg = if (colors.isNothing) tokens.surfaceCard else colors.surface
    val elevatedBg = if (colors.isNothing) tokens.surfaceLow else colors.surfaceElevated
    val cardBorder = if (colors.isNothing) tokens.hairline else colors.hairline
    val headerInk = if (colors.isNothing) tokens.inkSecondary else colors.textSecondary
    val titleInk = if (colors.isNothing) tokens.inkPrimary else colors.textPrimary
    val subtitleInk = if (colors.isNothing) tokens.inkSecondary else colors.textSecondary
    val metaInk = if (colors.isNothing) tokens.inkTertiary else colors.textSecondary.copy(alpha = 0.85f)
    val accentRedBg = if (colors.isNothing) tokens.nothingRedDim else colors.dangerContainer
    val accentRedInk = if (colors.isNothing) tokens.nothingRedText else colors.danger
    val activeDotColor = if (colors.isDark) Color(0xFF34D399) else Color(0xFF059669)
    val activeTextInk = if (colors.isDark) Color(0xFF34D399) else Color(0xFF047857)
    val dividerColor = cardBorder.copy(alpha = 0.7f)

    val currentSessionId = remember(context, uid) {
        DeviceSessionManager.getOrCreateSessionId(context.applicationContext)
    }
    val localFallbackSession = remember(context, uid, currentSessionId) {
        DeviceSessionManager.buildLocalCurrentSession(context.applicationContext, uid)
    }
    val observedSessions by remember(uid, currentSessionId) {
        DeviceSessionManager.observeActiveSessions(uid = uid, currentSessionId = currentSessionId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val streamError by DeviceSessionManager.sessionsError.collectAsStateWithLifecycle()

    val displaySessions = remember(observedSessions, localFallbackSession, currentSessionId) {
        if (observedSessions.isEmpty()) {
            listOf(localFallbackSession)
        } else {
            val hasCurrent = observedSessions.any { it.isCurrentSession(currentSessionId) }
            val merged = if (hasCurrent) observedSessions else listOf(localFallbackSession) + observedSessions
            sortSessionsForDisplay(merged, currentSessionId)
        }
    }
    val currentDevice = displaySessions.firstOrNull { it.isCurrentSession(currentSessionId) } ?: localFallbackSession
    val otherDevices = remember(displaySessions, currentSessionId) {
        displaySessions.filter { !it.isCurrentSession(currentSessionId) }
    }

    var targetLogoutSession by remember { mutableStateOf<DeviceSession?>(null) }
    var showLogoutAllDialog by remember { mutableStateOf(false) }
    var busySessionId by remember { mutableStateOf<String?>(null) }
    var isLoggingOutAll by remember { mutableStateOf(false) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var feedbackIsError by remember { mutableStateOf(false) }

    val activeCount = displaySessions.size
    val cardShape = RoundedCornerShape(NothingMotion.CardCorner)

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("active_devices_section")
    ) {
        // Section header + live active count pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (colors.isNothing) "ACTIVE DEVICES" else "Active Devices",
                style = if (colors.isNothing) {
                    NothingTextStyles.MonoMeta.copy(
                        fontSize = 10.5.sp,
                        letterSpacing = 1.2.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                } else {
                    MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.4.sp
                    )
                },
                color = headerInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Surface(
                shape = CircleShape,
                color = cardBg,
                border = BorderStroke(1.dp, cardBorder),
                modifier = Modifier.testTag("active_devices_count_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(activeDotColor)
                    )
                    Text(
                        text = "$activeCount ACTIVE",
                        style = NothingTextStyles.MonoPill.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontFeatureSettings = "tnum",
                            fontSize = 10.sp
                        ),
                        color = titleInk,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // Inline feedback or listener error banner
        val bannerText = feedbackMessage ?: streamError
        val bannerIsError = if (feedbackMessage != null) feedbackIsError else streamError != null
        if (!bannerText.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (bannerIsError) accentRedBg else elevatedBg,
                border = BorderStroke(
                    1.dp,
                    if (bannerIsError) accentRedInk.copy(alpha = 0.4f) else cardBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("active_devices_feedback_banner")
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (bannerIsError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = if (bannerIsError) accentRedInk else activeTextInk,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = bannerText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = if (colors.isNothing) GeistSansFontFamily else MaterialTheme.typography.bodySmall.fontFamily,
                            fontWeight = FontWeight.Medium
                        ),
                        color = titleInk,
                        modifier = Modifier.weight(1f)
                    )
                    if (feedbackMessage != null) {
                        IconButton(
                            onClick = { feedbackMessage = null },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss status message",
                                tint = subtitleInk,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // Main card container
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(cardBg, cardShape)
                .border(BorderStroke(1.dp, cardBorder), cardShape)
                .padding(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Pinned THIS DEVICE card
                DeviceSessionRowCard(
                    session = currentDevice,
                    isCurrentDevice = true,
                    isBusy = false,
                    onRequestLogout = null,
                    elevatedBg = elevatedBg,
                    cardBorder = cardBorder,
                    titleInk = titleInk,
                    subtitleInk = subtitleInk,
                    metaInk = metaInk,
                    accentRedBg = accentRedBg,
                    accentRedInk = accentRedInk,
                    activeDotColor = activeDotColor,
                    activeTextInk = activeTextInk,
                    isNothing = colors.isNothing,
                    modifier = Modifier.testTag("active_device_current_card")
                )

                if (otherDevices.isNotEmpty()) {
                    HorizontalDivider(color = dividerColor)

                    Text(
                        text = "OTHER ACTIVE SESSIONS (${otherDevices.size})",
                        style = NothingTextStyles.MonoPill.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontFeatureSettings = "tnum",
                            fontSize = 10.sp
                        ),
                        color = metaInk,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        otherDevices.forEach { session ->
                            DeviceSessionRowCard(
                                session = session,
                                isCurrentDevice = false,
                                isBusy = isLoggingOutAll || busySessionId == session.sessionId,
                                onRequestLogout = {
                                    FeedbackManager.playUiTap()
                                    targetLogoutSession = session
                                },
                                elevatedBg = elevatedBg,
                                cardBorder = cardBorder,
                                titleInk = titleInk,
                                subtitleInk = subtitleInk,
                                metaInk = metaInk,
                                accentRedBg = accentRedBg,
                                accentRedInk = accentRedInk,
                                activeDotColor = activeDotColor,
                                activeTextInk = activeTextInk,
                                isNothing = colors.isNothing,
                                modifier = Modifier.testTag("active_device_card_${session.sessionId}")
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            FeedbackManager.playUiTap()
                            showLogoutAllDialog = true
                        },
                        enabled = !isLoggingOutAll && busySessionId == null && uid.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, accentRedInk.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = accentRedBg.copy(alpha = if (colors.isDark) 0.7f else 0.55f),
                            contentColor = accentRedInk,
                            disabledContentColor = metaInk
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("active_devices_logout_all_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(18.dp)
                        )
                        Text(
                            text = if (isLoggingOutAll) {
                                "Logging out other devices…"
                            } else {
                                "Log Out All Other Devices"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = if (colors.isNothing) GeistMonoFontFamily else MaterialTheme.typography.labelLarge.fontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Text(
                        text = "No other active sessions signed into this account.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = if (colors.isNothing) GeistSansFontFamily else MaterialTheme.typography.bodySmall.fontFamily
                        ),
                        color = metaInk,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                }
            }
        }
    }

    targetLogoutSession?.let { target ->
        AlertDialog(
            onDismissRequest = { targetLogoutSession = null },
            containerColor = cardBg,
            titleContentColor = titleInk,
            textContentColor = subtitleInk,
            title = {
                Text(
                    text = "Log out ${target.deviceName}?",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Text(
                    text = "This will immediately sign out ${target.deviceName} and stop push notifications to that device.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val toRevoke = target
                        targetLogoutSession = null
                        busySessionId = toRevoke.sessionId
                        feedbackMessage = null
                        scope.launch {
                            val res = DeviceSessionManager.revokeSession(
                                context = context.applicationContext,
                                uid = uid,
                                targetSessionId = toRevoke.sessionId,
                                targetFcmToken = toRevoke.fcmToken
                            )
                            busySessionId = null
                            res.onSuccess {
                                feedbackIsError = false
                                feedbackMessage = "Logged out ${toRevoke.deviceName}."
                            }.onFailure { err ->
                                feedbackIsError = true
                                feedbackMessage = err.message ?: "Failed to log out device."
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (colors.isNothing) tokens.nothingRed else colors.danger,
                        contentColor = if (colors.isNothing) Color.White else MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Log Out")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { targetLogoutSession = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = titleInk)
                }
            }
        )
    }

    if (showLogoutAllDialog) {
        val count = otherDevices.size
        AlertDialog(
            onDismissRequest = { showLogoutAllDialog = false },
            containerColor = cardBg,
            titleContentColor = titleInk,
            textContentColor = subtitleInk,
            title = {
                Text(
                    text = "Log out $count other ${if (count == 1) "device" else "devices"}?",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Text(
                    text = "Every other active session will be signed out remotely. This device will remain signed in.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targets = otherDevices.toList()
                        showLogoutAllDialog = false
                        isLoggingOutAll = true
                        feedbackMessage = null
                        scope.launch {
                            val res = DeviceSessionManager.revokeAllOtherSessions(
                                context = context.applicationContext,
                                uid = uid,
                                currentActiveSessions = targets
                            )
                            isLoggingOutAll = false
                            res.onSuccess { revokedCount ->
                                feedbackIsError = false
                                feedbackMessage = if (revokedCount == 1) {
                                    "Logged out 1 other device."
                                } else {
                                    "Logged out $revokedCount other devices."
                                }
                            }.onFailure { err ->
                                feedbackIsError = true
                                feedbackMessage = err.message ?: "Failed to log out other devices."
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (colors.isNothing) tokens.nothingRed else colors.danger,
                        contentColor = if (colors.isNothing) Color.White else MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Log Out All")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showLogoutAllDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = titleInk)
                }
            }
        )
    }
}

@Composable
private fun DeviceSessionRowCard(
    session: DeviceSession,
    isCurrentDevice: Boolean,
    isBusy: Boolean,
    onRequestLogout: (() -> Unit)?,
    elevatedBg: Color,
    cardBorder: Color,
    titleInk: Color,
    subtitleInk: Color,
    metaInk: Color,
    accentRedBg: Color,
    accentRedInk: Color,
    activeDotColor: Color,
    activeTextInk: Color,
    isNothing: Boolean,
    modifier: Modifier = Modifier
) {
    val iconVector = when (session.deviceTypeEnum) {
        DeviceType.TABLET -> Icons.Rounded.TabletAndroid
        DeviceType.EMULATOR -> Icons.Rounded.Computer
        DeviceType.PHONE -> Icons.Rounded.PhoneAndroid
    }
    val relativeStatus = if (isCurrentDevice) {
        "ACTIVE NOW"
    } else {
        formatRelativeLastActive(session.lastActiveAtMs)
    }
    val osLine = buildString {
        if (session.androidVersion.isNotBlank()) {
            append(session.androidVersion)
        } else {
            append("Android")
        }
        if (session.appVersionName.isNotBlank()) {
            append(" • Morgan v")
            append(session.appVersionName)
            if (session.appVersionCode > 0) {
                append(" (")
                append(session.appVersionCode)
                append(")")
            }
        }
    }
    val signedInLine = "Signed in ${formatSessionTimestamp(session.createdAtMs)}"

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = elevatedBg,
        border = BorderStroke(
            width = 1.dp,
            color = if (isCurrentDevice) accentRedInk.copy(alpha = 0.28f) else cardBorder
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = if (isCurrentDevice) accentRedBg else cardBorder.copy(alpha = 0.25f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = iconVector,
                            contentDescription = session.deviceTypeEnum.name,
                            tint = if (isCurrentDevice) accentRedInk else titleInk,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = session.deviceName.ifBlank { "Android Device" },
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = if (isNothing) GeistSansFontFamily else MaterialTheme.typography.titleSmall.fontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = titleInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isCurrentDevice) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = accentRedBg
                            ) {
                                Text(
                                    text = "THIS DEVICE",
                                    style = NothingTextStyles.MonoPill.copy(
                                        fontFamily = GeistMonoFontFamily,
                                        fontFeatureSettings = "tnum",
                                        fontSize = 9.sp
                                    ),
                                    color = accentRedInk,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        val showLiveDot = isCurrentDevice || relativeStatus == "ACTIVE NOW"
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (showLiveDot) activeDotColor else metaInk)
                        )
                        Text(
                            text = relativeStatus,
                            style = NothingTextStyles.MonoTimestamp.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontFeatureSettings = "tnum",
                                fontWeight = if (showLiveDot) FontWeight.SemiBold else FontWeight.Normal,
                                fontSize = 10.5.sp
                            ),
                            color = if (showLiveDot) activeTextInk else subtitleInk,
                            maxLines = 1
                        )
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(start = 50.dp)
            ) {
                Text(
                    text = osLine,
                    style = NothingTextStyles.MonoMeta.copy(
                        fontFamily = GeistMonoFontFamily,
                        fontFeatureSettings = "tnum",
                        fontSize = 10.5.sp
                    ),
                    color = subtitleInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = signedInLine,
                    style = NothingTextStyles.MonoTimestamp.copy(
                        fontFamily = GeistMonoFontFamily,
                        fontFeatureSettings = "tnum",
                        fontSize = 10.sp
                    ),
                    color = metaInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!isCurrentDevice && onRequestLogout != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(
                        onClick = onRequestLogout,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, accentRedInk.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = accentRedInk,
                            disabledContentColor = metaInk
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("active_device_logout_${session.sessionId}")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(16.dp)
                        )
                        Text(
                            text = if (isBusy) "Logging out…" else "Log Out",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = if (isNothing) GeistMonoFontFamily else MaterialTheme.typography.labelMedium.fontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
