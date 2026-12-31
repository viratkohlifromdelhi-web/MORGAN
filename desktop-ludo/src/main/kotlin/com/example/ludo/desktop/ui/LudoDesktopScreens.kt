package com.example.ludo.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ludo.*
import com.example.ludo.desktop.SavedDesktopSession
import kotlinx.coroutines.delay
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

@Composable
fun DotGridBackdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val palette = LocalNothingPalette.current
    Box(modifier = modifier.fillMaxSize().background(palette.bgBase)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = 22.dp.toPx()
            val dotR = 1.dp.toPx()
            var y = step / 2f
            while (y < size.height) {
                var x = step / 2f
                while (x < size.width) {
                    drawCircle(palette.dotGridColor, dotR, Offset(x, y))
                    x += step
                }
                y += step
            }
        }
        content()
    }
}

@Composable
fun SignInDesktopScreen(
    firebaseConfigured: Boolean,
    isLoading: Boolean,
    errorMessage: String?,
    infoMessage: String? = null,
    onSignIn: (identifier: String, password: String) -> Unit,
    onSignUp: (identifier: String, password: String, displayName: String) -> Unit,
    onForgotPassword: (identifier: String) -> Unit = {},
    onContinueOffline: () -> Unit,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val palette = LocalNothingPalette.current
    var isSignUp by remember { mutableStateOf(false) }
    var identifier by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }

    DotGridBackdrop {
        Row(
            modifier = Modifier.align(Alignment.TopEnd).padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onToggleTheme) {
                Icon(
                    imageVector = if (darkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                    contentDescription = "Toggle theme",
                    tint = palette.inkPrimary
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .padding(24.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(palette.surfaceCard)
                .border(1.dp, palette.hairline, RoundedCornerShape(22.dp))
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier.size(10.dp).clip(CircleShape).background(palette.nothingRed)
                )
                Text(
                    text = "MORGAN LUDO.",
                    style = MaterialTheme.typography.displaySmall,
                    color = palette.inkPrimary
                )
            }
            Text(
                text = "Windows Desktop Edition · Cross-play with Morgan Android rooms",
                style = MaterialTheme.typography.bodySmall,
                color = palette.inkSecondary
            )

            if (!firebaseConfigured) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.nothingRedDim)
                        .border(1.dp, palette.nothingRed.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = "Online Firebase API key is missing in this build. You can play Offline (Local / Bots) right away.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.nothingRedText
                    )
                }
            }

            if (isSignUp) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            OutlinedTextField(
                value = identifier,
                onValueChange = { identifier = it },
                label = { Text("Email or @username") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.nothingRedText
                )
            }
            if (!infoMessage.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.surfaceLow)
                        .border(1.dp, palette.hairlineStrong, RoundedCornerShape(10.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        text = infoMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkPrimary
                    )
                }
            }

            Button(
                onClick = {
                    if (isSignUp) onSignUp(identifier, password, displayName)
                    else onSignIn(identifier, password)
                },
                enabled = !isLoading && firebaseConfigured,
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.inkPrimary,
                    contentColor = palette.surfaceCard
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.surfaceCard)
                } else {
                    Text(if (isSignUp) "CREATE ACCOUNT" else "SIGN IN", style = MaterialTheme.typography.labelMedium)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (isSignUp) Arrangement.Center else Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { isSignUp = !isSignUp }) {
                    Text(
                        text = if (isSignUp) "Already have an account? Sign in" else "Create account",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary
                    )
                }
                if (!isSignUp) {
                    TextButton(
                        onClick = { onForgotPassword(identifier) },
                        enabled = !isLoading && firebaseConfigured
                    ) {
                        Text(
                            text = "Forgot password?",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.nothingRedText
                        )
                    }
                }
            }

            HorizontalDivider(color = palette.hairline)

            OutlinedButton(
                onClick = onContinueOffline,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Default.SmartToy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("CONTINUE OFFLINE (LOCAL / BOTS)", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LobbyDesktopScreen(
    session: SavedDesktopSession?,
    isOfflineMode: Boolean,
    isBusy: Boolean,
    errorMessage: String?,
    darkTheme: Boolean,
    soundEnabled: Boolean,
    onToggleTheme: () -> Unit,
    onToggleSound: () -> Unit,
    onSignOut: () -> Unit,
    onCreateOnlineRoom: (maxPlayers: Int, rules: LudoRulesConfig) -> Unit,
    onJoinOnlineRoom: (code: String) -> Unit,
    onStartOfflineMatch: (playerCount: Int, rules: LudoRulesConfig, passAndPlay: Boolean) -> Unit
) {
    val palette = LocalNothingPalette.current
    var selectedMode by remember { mutableStateOf(LudoMode.CLASSICAL) }
    var selectedSubtype by remember { mutableStateOf(LudoAlphaSubtype.DYNAMIC_ARENA) }
    var maxPlayers by remember { mutableStateOf(4) }
    var joinCode by remember { mutableStateOf("") }
    var menuExpanded by remember { mutableStateOf(false) }

    val effectiveRules = remember(selectedMode, selectedSubtype, maxPlayers) {
        when (selectedMode) {
            LudoMode.CLASSICAL -> LudoRulesConfig.classicalDefault(4).normalized(maxPlayers)
            LudoMode.ALPHA -> LudoRulesConfig.alphaWithSubtype(selectedSubtype, maxPlayers)
        }
    }

    DotGridBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Top Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(palette.nothingRed))
                    Text("MORGAN LUDO.", style = MaterialTheme.typography.headlineSmall, color = palette.inkPrimary)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(palette.surfaceLow)
                            .border(1.dp, palette.hairline, RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (isOfflineMode) "OFFLINE" else "ONLINE",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOfflineMode) palette.inkSecondary else palette.nothingRedText
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (session != null && !isOfflineMode) {
                        Text(
                            text = session.displayName.ifBlank { session.username },
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.inkSecondary
                        )
                    }
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Menu", tint = palette.inkPrimary)
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = palette.surfaceCard,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (soundEnabled) "Sound: On" else "Sound: Off", color = palette.inkPrimary) },
                                leadingIcon = {
                                    Icon(
                                        if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                        null,
                                        tint = palette.inkPrimary
                                    )
                                },
                                onClick = { onToggleSound(); menuExpanded = false }
                            )
                            DropdownMenuItem(
                                text = { Text(if (darkTheme) "White Ceramic Theme" else "Dark OLED Theme", color = palette.inkPrimary) },
                                leadingIcon = { Icon(if (darkTheme) Icons.Default.LightMode else Icons.Default.DarkMode, null, tint = palette.inkPrimary) },
                                onClick = { onToggleTheme(); menuExpanded = false }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isOfflineMode) "Sign in to Online" else "Sign out", color = palette.inkPrimary) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Logout, null, tint = palette.inkPrimary) },
                                onClick = { onSignOut(); menuExpanded = false }
                            )
                        }
                    }
                }
            }

            // Two-column desktop lobby body
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.Top
            ) {
                // Left Card: Mode Selection (Classical vs Alpha + Subtypes)
                Column(
                    modifier = Modifier
                        .weight(1.35f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.surfaceCard)
                        .border(1.dp, palette.hairline, RoundedCornerShape(18.dp))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("GAME MODE", style = MaterialTheme.typography.labelSmall, color = palette.inkTertiary)

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        LudoMode.entries.forEach { mode ->
                            val selected = selectedMode == mode
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) palette.inkPrimary else palette.surfaceLow)
                                    .border(1.dp, if (selected) palette.inkPrimary else palette.hairline, RoundedCornerShape(14.dp))
                                    .clickable { selectedMode = mode }
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (selected) palette.surfaceCard else palette.inkPrimary
                                )
                                Text(
                                    text = mode.tagline,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selected) palette.surfaceCard.copy(alpha = 0.78f) else palette.inkSecondary
                                )
                            }
                        }
                    }

                    Text(
                        text = selectedMode.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary
                    )

                    if (selectedMode == LudoMode.ALPHA) {
                        HorizontalDivider(color = palette.hairline)
                        Text("ALPHA SUBTYPE", style = MaterialTheme.typography.labelSmall, color = palette.inkTertiary)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LudoAlphaSubtype.entries.forEach { sub ->
                                val active = selectedSubtype == sub
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (active) palette.nothingRedDim else palette.surfaceLow)
                                        .border(
                                            1.dp,
                                            if (active) palette.nothingRed else palette.hairline,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable {
                                            selectedSubtype = sub
                                            if (sub == LudoAlphaSubtype.TEAM_2V2) maxPlayers = 4
                                        }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(sub.label, style = MaterialTheme.typography.titleMedium, color = palette.inkPrimary)
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(if (active) palette.nothingRed else palette.surfaceCard)
                                                    .border(1.dp, if (active) palette.nothingRed else palette.hairline, RoundedCornerShape(4.dp))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    sub.shortBadge,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (active) Color.White else palette.inkSecondary
                                                )
                                            }
                                        }
                                        Text(sub.description, style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = palette.hairline)
                    Text("PLAYERS", style = MaterialTheme.typography.labelSmall, color = palette.inkTertiary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val allowed = if (selectedMode == LudoMode.ALPHA && selectedSubtype == LudoAlphaSubtype.TEAM_2V2) {
                            listOf(4)
                        } else listOf(2, 3, 4, 5, 6)
                        allowed.forEach { count ->
                            val active = maxPlayers == count
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) palette.inkPrimary else palette.surfaceLow)
                                    .border(1.dp, if (active) palette.inkPrimary else palette.hairline, RoundedCornerShape(10.dp))
                                    .clickable { maxPlayers = count }
                            ) {
                                Text(
                                    "${count}P",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) palette.surfaceCard else palette.inkPrimary
                                )
                            }
                        }
                    }
                }

                // Right Column: Create / Join / Offline Launchers
                Column(
                    modifier = Modifier.weight(0.95f),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (!errorMessage.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.nothingRedDim)
                                .border(1.dp, palette.nothingRed, RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            Text(errorMessage, style = MaterialTheme.typography.bodySmall, color = palette.nothingRedText)
                        }
                    }

                    if (!isOfflineMode) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(palette.surfaceCard)
                                .border(1.dp, palette.hairline, RoundedCornerShape(18.dp))
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("ONLINE ROOMS · CROSS-PLAY", style = MaterialTheme.typography.labelSmall, color = palette.inkTertiary)
                            Text(
                                "Mode: ${effectiveRules.modeBadgeText} · ${maxPlayers}P · 60s timer",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkSecondary
                            )
                            Button(
                                onClick = { onCreateOnlineRoom(maxPlayers, effectiveRules) },
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = palette.nothingRed, contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("CREATE ONLINE ROOM", style = MaterialTheme.typography.labelMedium)
                            }
                            HorizontalDivider(color = palette.hairline)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = joinCode,
                                    onValueChange = { joinCode = LudoEngine.normalizeRoomCode(it) },
                                    label = { Text("4-digit code") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = { onJoinOnlineRoom(joinCode) },
                                    enabled = !isBusy && LudoEngine.isValidRoomCode(joinCode),
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.inkPrimary, contentColor = palette.surfaceCard),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.height(54.dp)
                                ) {
                                    Text("JOIN", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(palette.surfaceCard)
                            .border(1.dp, palette.hairline, RoundedCornerShape(18.dp))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("PLAY OFFLINE · LOCAL", style = MaterialTheme.typography.labelSmall, color = palette.inkTertiary)
                        Text(
                            "Play vs. smart bots or share this PC for Pass-and-Play (2–6P) with the same 60-second clock.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary
                        )
                        Button(
                            onClick = { onStartOfflineMatch(maxPlayers, effectiveRules, false) },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = palette.inkPrimary, contentColor = palette.surfaceCard),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Default.SmartToy, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("PLAY VS BOTS (${maxPlayers}P)", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = { onStartOfflineMatch(maxPlayers, effectiveRules, true) },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(46.dp)
                        ) {
                            Icon(Icons.Default.People, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("PASS & PLAY (${maxPlayers}P)", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    // Active Rules Summary Pills (wraps cleanly on narrow 920px windows)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        effectiveRules.summaryBadges().forEach { badge ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.surfaceLow)
                                    .border(1.dp, palette.hairline, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(badge, style = MaterialTheme.typography.labelSmall, color = palette.inkSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WaitingRoomDesktopScreen(
    snapshot: LudoRoomSnapshot,
    currentUid: String,
    isBusy: Boolean,
    errorMessage: String?,
    onStartMatch: () -> Unit,
    onLeave: () -> Unit
) {
    val palette = LocalNothingPalette.current
    val isHost = snapshot.meta.hostUid == currentUid
    val slots = remember(snapshot.players, snapshot.meta.hostUid, snapshot.meta.maxPlayers) {
        buildLudoWaitingRoomSlots(
            rawPlayers = snapshot.players.values,
            hostUid = snapshot.meta.hostUid,
            currentUserId = currentUid,
            maxPlayers = snapshot.meta.maxPlayers
        )
    }
    val filledCount = slots.count { it is LudoWaitingSlot.Filled }
    val hostName = snapshot.playerByUid(snapshot.meta.hostUid)?.handle.orEmpty()
    var copied by remember { mutableStateOf(false) }
    var showRulesDialog by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    DotGridBackdrop {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .padding(24.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(palette.surfaceCard)
                .border(1.dp, palette.hairline, RoundedCornerShape(22.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconButton(onClick = onLeave) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Leave lobby", tint = palette.inkPrimary)
                    }
                    Column {
                        Text("WAITING ROOM", style = MaterialTheme.typography.headlineSmall, color = palette.inkPrimary)
                        Text(
                            "Room ${snapshot.meta.roomCode} · ${snapshot.meta.maxPlayers} seats",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.inkSecondary
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    // Read-only Mode Badge
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.surfaceLow)
                            .border(1.dp, palette.hairline, RoundedCornerShape(8.dp))
                            .clickable { showRulesDialog = true }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(
                            snapshot.meta.effectiveRules.modeBadgeText,
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.inkPrimary
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                Toolkit.getDefaultToolkit().systemClipboard.setContents(
                                    StringSelection(snapshot.meta.roomCode), null
                                )
                                copied = true
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(40.dp)
                    ) {
                        Icon(if (copied) Icons.Default.Check else Icons.Default.ContentCopy, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (copied) "COPIED" else "COPY CODE", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            // Fixed-height 2-column player slot grid
            val rows = slots.chunked(2)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { rowSlots ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        rowSlots.forEach { slot ->
                            WaitingRoomSlotCard(slot = slot, modifier = Modifier.weight(1f))
                        }
                        if (rowSlots.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(errorMessage, style = MaterialTheme.typography.bodySmall, color = palette.nothingRedText)
            }

            // Fixed single-line helper text slot
            Text(
                text = ludoWaitingRoomHelperText(filledCount, snapshot.meta.maxPlayers, isHost, hostName),
                style = MaterialTheme.typography.bodySmall,
                color = palette.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onLeave,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("LEAVE", style = MaterialTheme.typography.labelMedium)
                }
                if (isHost) {
                    Button(
                        onClick = onStartMatch,
                        enabled = !isBusy && filledCount >= 2,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.nothingRed, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("START MATCH", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }

    if (showRulesDialog) {
        ModeRulesDialog(snapshot.meta.effectiveRules, onDismiss = { showRulesDialog = false })
    }
}

@Composable
private fun WaitingRoomSlotCard(slot: LudoWaitingSlot, modifier: Modifier = Modifier) {
    val palette = LocalNothingPalette.current
    Row(
        modifier = modifier
            .height(68.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (slot is LudoWaitingSlot.Filled) palette.surfaceLow else palette.bgBase)
            .border(1.dp, palette.hairline, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        when (slot) {
            is LudoWaitingSlot.Filled -> {
                val seatColor = LudoSeat.fromIndex(slot.seatIndex).composeColor()
                Box(modifier = Modifier.size(16.dp).clip(CircleShape).background(seatColor))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = slot.displayName + if (slot.isLocalUser) " (You)" else "",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${slot.colorLabel}${if (slot.isHost) " · HOST" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (slot.isHost) palette.nothingRedText else palette.inkTertiary,
                        maxLines = 1
                    )
                }
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (slot.isOnline) Color(0xFF22C55E) else palette.inkTertiary)
                )
            }
            is LudoWaitingSlot.Empty -> {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, palette.hairline, CircleShape)
                )
                Text(
                    text = "Open · ${slot.expectedColorLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkTertiary,
                    maxLines = 1
                )
            }
        }
    }
}

private enum class RightRailTab(val label: String) {
    MATCH("Match"),
    CHAT("Chat"),
    VOICE("Voice")
}

@Composable
fun GameDesktopScreen(
    snapshot: LudoRoomSnapshot,
    currentUid: String,
    isRolling: Boolean,
    errorMessage: String?,
    darkTheme: Boolean,
    soundEnabled: Boolean,
    isOnline: Boolean = snapshot.meta.roomCode != "SOLO",
    roomChatMessages: List<com.example.ludo.desktop.DesktopLudoChatMessage> = emptyList(),
    voiceParticipants: List<com.example.ludo.desktop.DesktopVoiceParticipant> = emptyList(),
    voiceControls: com.example.ludo.desktop.DesktopVoiceControls = com.example.ludo.desktop.DesktopVoiceControls(),
    bridgeState: com.example.ludo.desktop.BridgeLiveState = com.example.ludo.desktop.BridgeLiveState(),
    isAgoraConfigured: Boolean = false,
    onSendRoomChat: (text: String, isQuickEmoji: Boolean, replyToSender: String, replyToPreview: String) -> Unit = { _, _, _, _ -> },
    onJoinVoice: () -> Unit = {},
    onLeaveVoice: () -> Unit = {},
    onToggleVoiceMute: () -> Unit = {},
    onToggleVoiceDeafen: () -> Unit = {},
    onToggleHostMute: (String, Boolean) -> Unit = { _, _ -> },
    onOpenCompanion: () -> Unit = {},
    onTypingChanged: (Boolean) -> Unit = {},
    onRoll: () -> Unit,
    onMoveToken: (Int) -> Unit,
    onSendReaction: (String) -> Unit,
    onToggleTheme: () -> Unit,
    onToggleSound: () -> Unit,
    onPlayAgain: (() -> Unit)?,
    onLeave: () -> Unit,
    serverNowMsProvider: () -> Long = { System.currentTimeMillis() },
    escapeSignal: Int = 0
) {
    val palette = LocalNothingPalette.current
    val game = snapshot.game
    val rules = snapshot.meta.effectiveRules
    val localSeat = snapshot.playerByUid(currentUid)?.seat ?: snapshot.activeSeats.firstOrNull() ?: 0
    val isMyTurn = game.phase != LudoGamePhase.FINISHED && game.turnSeat == localSeat
    val validTokens = remember(game.tokens, game.turnSeat, game.diceValue, game.phase, rules) {
        if (game.phase == LudoGamePhase.MOVE && isMyTurn) {
            LudoEngine.getValidTokenIndices(game, localSeat, game.diceValue, snapshot.isSixPlayerBoard, rules, snapshot.leftSeats).toSet()
        } else emptySet()
    }

    // Monotonic 60-second timer anchored once per turnKey using authoritative server clock offset
    val turnKey = remember(game.matchId, game.turnSeat, game.phase, game.turnStartedAt, game.seq) {
        LudoTurnTimerMath.buildTurnKey(game.matchId, game.turnSeat, game.phase, game.turnStartedAt, game.seq)
    }
    val anchor = remember(turnKey) {
        val nowMono = LudoTurnTimerMath.monotonicMillis()
        val serverNow = serverNowMsProvider()
        val rem = LudoTurnTimerMath.computeAuthoritativeRemainingMs(
            turnExpiresAt = game.turnExpiresAt,
            turnStartedAt = game.turnStartedAt,
            turnDurationMs = game.turnDurationMs,
            serverNowMs = serverNow
        )
        LudoTurnTimerAnchor(turnKey, nowMono, rem, game.turnDurationMs)
    }
    var timerProgress by remember(turnKey) { mutableFloatStateOf(anchor.progressAt(anchor.anchorElapsedMs)) }
    var timerSeconds by remember(turnKey) { mutableIntStateOf(anchor.wholeSecondsAt(anchor.anchorElapsedMs)) }

    LaunchedEffect(anchor, game.phase) {
        if (game.phase == LudoGamePhase.FINISHED) return@LaunchedEffect
        var lastP = timerProgress
        var lastS = timerSeconds
        while (true) {
            val nowMono = LudoTurnTimerMath.monotonicMillis()
            val p = LudoTurnTimerMath.clampMonotonicProgress(anchor.progressAt(nowMono), lastP)
            val s = LudoTurnTimerMath.clampMonotonicSeconds(anchor.wholeSecondsAt(nowMono), lastS, anchor.maxWholeSeconds)
            if (p != lastP) { lastP = p; timerProgress = p }
            if (s != lastS) { lastS = s; timerSeconds = s }
            if (p <= 0f) break
            delay(50L)
        }
    }

    var menuExpanded by remember { mutableStateOf(false) }
    var showRulesDialog by remember { mutableStateOf(false) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var rightTab by remember { mutableStateOf(RightRailTab.MATCH) }
    var lastSeenChatCount by remember { mutableIntStateOf(0) }
    val unreadChatCount = (roomChatMessages.size - lastSeenChatCount).coerceAtLeast(0)
    LaunchedEffect(escapeSignal) {
        if (escapeSignal > 0) {
            menuExpanded = false
            showRulesDialog = false
            showEmojiPicker = false
        }
    }
    LaunchedEffect(rightTab, roomChatMessages.size) {
        if (rightTab == RightRailTab.CHAT) {
            lastSeenChatCount = roomChatMessages.size
        }
    }
    var showDrama by remember(game.dramaBannerSeq) { mutableStateOf(game.dramaBanner.isNotBlank()) }
    LaunchedEffect(game.dramaBannerSeq) {
        if (game.dramaBanner.isNotBlank()) {
            delay(2_200L)
            showDrama = false
        }
    }

    DotGridBackdrop {
        Row(
            modifier = Modifier.fillMaxSize().padding(18.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // LEFT RAIL: Player list
            Column(
                modifier = Modifier
                    .width(230.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.surfaceCard)
                    .border(1.dp, palette.hairline, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(palette.nothingRed))
                    Text("PLAYERS", style = MaterialTheme.typography.labelSmall, color = palette.inkTertiary)
                }
                HorizontalDivider(color = palette.hairline)

                snapshot.orderedPlayers.forEach { p ->
                    val seatColor = LudoSeat.fromIndex(p.seat).composeColor()
                    val isTurn = game.phase != LudoGamePhase.FINISHED && game.turnSeat == p.seat
                    val finishedRank = game.finishOrder.indexOf(p.seat)
                    val captures = game.captures[p.seat] ?: 0
                    val homeCount = game.tokensForSeat(p.seat).count { it == LudoEngine.homeStep(snapshot.isSixPlayerBoard) }
                    val lastRx = game.lastReaction?.takeIf { it.seat == p.seat }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isTurn) palette.nothingRedDim else palette.surfaceLow)
                            .border(
                                width = if (isTurn) 1.5.dp else 1.dp,
                                color = if (isTurn) palette.nothingRed else palette.hairline,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(seatColor))
                            Text(
                                text = p.displayName.ifBlank { p.seatEnum.label },
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp),
                                color = palette.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (finishedRank >= 0) {
                                Text(
                                    "#${finishedRank + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.nothingRedText
                                )
                            } else if (lastRx != null) {
                                Text(lastRx.text, fontSize = 14.sp)
                            }
                        }
                        Text(
                            text = "${p.seatEnum.label} · $homeCount/${rules.tokensPerPlayer} home · $captures cuts",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.inkSecondary
                        )
                    }
                }

                Spacer(Modifier.weight(1f))
                Text(
                    text = "Keys: Space/Enter Roll · 1–4 Move",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.inkTertiary
                )
            }

            // CENTER: Large Square Ludo Board + Drama Toast
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.weight(1f).fillMaxHeight()
            ) {
                LudoDesktopBoardCanvas(
                    snapshot = snapshot,
                    localSeat = localSeat,
                    validTokenIndices = validTokens,
                    isMyTurnToMove = isMyTurn && game.phase == LudoGamePhase.MOVE,
                    onTokenClick = onMoveToken,
                    modifier = Modifier.fillMaxHeight().padding(vertical = 4.dp)
                )

                if (showDrama && game.dramaBanner.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 18.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(palette.inkPrimary)
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(game.dramaBanner, style = MaterialTheme.typography.labelMedium, color = palette.surfaceCard)
                    }
                }
            }

            // RIGHT RAIL: Match / Room Chat / Live Voice Tabs
            Column(
                modifier = Modifier
                    .width(288.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.surfaceCard)
                    .border(1.dp, palette.hairline, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (snapshot.meta.roomCode == "SOLO") "OFFLINE MATCH" else "ROOM ${snapshot.meta.roomCode}",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.inkPrimary
                        )
                        Text(
                            text = rules.modeBadgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.inkTertiary
                        )
                    }
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Match menu", tint = palette.inkPrimary)
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = palette.surfaceCard,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (soundEnabled) "Sound: On" else "Sound: Off", color = palette.inkPrimary) },
                                leadingIcon = {
                                    Icon(
                                        if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                        null,
                                        tint = palette.inkPrimary
                                    )
                                },
                                onClick = { onToggleSound(); menuExpanded = false }
                            )
                            DropdownMenuItem(
                                text = { Text(if (darkTheme) "White Ceramic Theme" else "Dark OLED Theme", color = palette.inkPrimary) },
                                leadingIcon = { Icon(if (darkTheme) Icons.Default.LightMode else Icons.Default.DarkMode, null, tint = palette.inkPrimary) },
                                onClick = { onToggleTheme(); menuExpanded = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Mode Rules", color = palette.inkPrimary) },
                                leadingIcon = { Icon(Icons.Default.Info, null, tint = palette.inkPrimary) },
                                onClick = { showRulesDialog = true; menuExpanded = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Leave Match", color = palette.nothingRedText) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Logout, null, tint = palette.nothingRedText) },
                                onClick = { onLeave(); menuExpanded = false }
                            )
                        }
                    }
                }

                // Segmented Match / Chat / Voice tab bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.surfaceLow)
                        .border(1.dp, palette.hairline, RoundedCornerShape(10.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    RightRailTab.entries.forEach { tab ->
                        val active = rightTab == tab
                        val showChatDot = tab == RightRailTab.CHAT && unreadChatCount > 0 && !active
                        val showVoiceDot = tab == RightRailTab.VOICE && bridgeState.voiceStatus == "connected"
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) palette.inkPrimary else Color.Transparent)
                                .clickable { rightTab = tab }
                                .padding(vertical = 7.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) palette.surfaceCard else palette.inkSecondary
                            )
                            if (showChatDot || showVoiceDot) {
                                Spacer(Modifier.width(4.dp))
                                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(palette.nothingRed))
                            }
                        }
                    }
                }

                HorizontalDivider(color = palette.hairline)

                when (rightTab) {
                    RightRailTab.CHAT -> {
                        InGameRoomChatPanel(
                            messages = roomChatMessages,
                            currentUid = currentUid,
                            isOnline = isOnline,
                            onSendText = onSendRoomChat,
                            onTypingChanged = onTypingChanged,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    }
                    RightRailTab.VOICE -> {
                        val channelId = com.example.ludo.desktop.DesktopAgoraTokenBuilder.ludoChannelId(snapshot.meta.roomCode)
                        InGameVoicePanel(
                            channelId = channelId,
                            isOnline = isOnline,
                            isAgoraConfigured = isAgoraConfigured,
                            isHost = snapshot.meta.hostUid == currentUid,
                            currentUid = currentUid,
                            participants = voiceParticipants,
                            voiceControls = voiceControls,
                            bridgeState = bridgeState,
                            onJoinVoice = onJoinVoice,
                            onLeaveVoice = onLeaveVoice,
                            onToggleMute = onToggleVoiceMute,
                            onToggleDeafen = onToggleVoiceDeafen,
                            onToggleHostMute = onToggleHostMute,
                            onOpenCompanion = onOpenCompanion,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    }
                    RightRailTab.MATCH -> {
                // Monotonic 60s countdown readout + bar
                val lowTime = timerSeconds <= LudoTurnTimerMath.LOW_TIME_WARNING_SECONDS
                val activePlayer = snapshot.playerBySeat(game.turnSeat)
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = if (isMyTurn) "YOUR TURN" else "${activePlayer?.seatEnum?.label?.uppercase() ?: "TURN"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isMyTurn) palette.nothingRedText else palette.inkSecondary
                        )
                        Text(
                            text = LudoTurnTimerMath.formatCompactSeconds(timerSeconds),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (lowTime) palette.nothingRedText else palette.inkPrimary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { timerProgress.coerceIn(0f, 1f) },
                        color = if (lowTime) palette.nothingRed else palette.inkPrimary,
                        trackColor = palette.surfaceLow,
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                    )
                }

                Spacer(Modifier.height(4.dp))

                LudoDiceWidget(
                    value = game.diceValue,
                    canRoll = isMyTurn && game.phase == LudoGamePhase.ROLL,
                    isRolling = isRolling,
                    size = 90.dp,
                    onClick = onRoll
                )

                Text(
                    text = when {
                        game.phase == LudoGamePhase.FINISHED -> "Match Finished"
                        isMyTurn && game.phase == LudoGamePhase.ROLL -> "Click dice or press Space to roll"
                        isMyTurn && game.phase == LudoGamePhase.MOVE && validTokens.isEmpty() -> "No legal moves — skipping…"
                        isMyTurn && game.phase == LudoGamePhase.MOVE -> "Click a glowing token (${validTokens.size} legal)"
                        else -> "Waiting for ${activePlayer?.displayName ?: "player"}…"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkSecondary,
                    textAlign = TextAlign.Center
                )

                if (isMyTurn && game.phase == LudoGamePhase.MOVE && validTokens.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        validTokens.sorted().forEach { tokenIdx ->
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.surfaceLow)
                                    .border(1.dp, palette.nothingRed, RoundedCornerShape(8.dp))
                                    .clickable { onMoveToken(tokenIdx) }
                            ) {
                                Text(
                                    "${tokenIdx + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.nothingRedText
                                )
                            }
                        }
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.nothingRedText,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(Modifier.weight(1f))

                HorizontalDivider(color = palette.hairline)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("QUICK REACTIONS", style = MaterialTheme.typography.labelSmall, color = palette.inkTertiary)
                    TextButton(
                        onClick = { showEmojiPicker = !showEmojiPicker },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text(
                            if (showEmojiPicker) "CLOSE" else "MORE",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.nothingRedText
                        )
                    }
                }
                if (showEmojiPicker) {
                    val reactionCatalog = remember {
                        listOf(
                            "🔥", "😂", "👏", "😮", "💀", "🎲", "👑", "😤",
                            "🥳", "😭", "😎", "🤝", "⚡", "💣", "🎯", "🏆",
                            "😅", "🫠", "🙏", "❤️", "👀", "🫡", "🎉", "🥶"
                        )
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(6),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(116.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.surfaceLow)
                            .border(1.dp, palette.hairline, RoundedCornerShape(12.dp))
                            .padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(reactionCatalog) { emoji ->
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.surfaceCard)
                                    .clickable {
                                        onSendReaction(emoji)
                                        showEmojiPicker = false
                                    }
                            ) {
                                Text(emoji, fontSize = 17.sp)
                            }
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("🔥", "😂", "👏", "😮", "💀").forEach { emoji ->
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.surfaceLow)
                                    .border(1.dp, palette.hairline, RoundedCornerShape(10.dp))
                                    .clickable { onSendReaction(emoji) }
                            ) {
                                Text(emoji, fontSize = 18.sp)
                            }
                        }
                    }
                }
                    }
                }
            }
        }

        // Match Finished Podium Overlay
        if (game.phase == LudoGamePhase.FINISHED) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .width(380.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(palette.surfaceCard)
                        .border(1.5.dp, palette.hairlineStrong, RoundedCornerShape(22.dp))
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("MATCH COMPLETE", style = MaterialTheme.typography.headlineSmall, color = palette.inkPrimary)
                    game.finishOrder.forEachIndexed { idx, seat ->
                        val p = snapshot.playerBySeat(seat)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (idx == 0) palette.nothingRedDim else palette.surfaceLow)
                                .border(1.dp, if (idx == 0) palette.nothingRed else palette.hairline, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("#${idx + 1}", style = MaterialTheme.typography.labelMedium, color = if (idx == 0) palette.nothingRedText else palette.inkSecondary)
                            Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(LudoSeat.fromIndex(seat).composeColor()))
                            Text(p?.displayName ?: LudoSeat.fromIndex(seat).label, style = MaterialTheme.typography.titleMedium, color = palette.inkPrimary)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                        OutlinedButton(onClick = onLeave, modifier = Modifier.weight(1f).height(46.dp)) {
                            Text("LOBBY", style = MaterialTheme.typography.labelMedium)
                        }
                        if (onPlayAgain != null) {
                            Button(
                                onClick = onPlayAgain,
                                colors = ButtonDefaults.buttonColors(containerColor = palette.nothingRed, contentColor = Color.White),
                                modifier = Modifier.weight(1f).height(46.dp)
                            ) {
                                Text("PLAY AGAIN", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRulesDialog) {
        ModeRulesDialog(rules, onDismiss = { showRulesDialog = false })
    }
}

@Composable
private fun ModeRulesDialog(rules: LudoRulesConfig, onDismiss: () -> Unit) {
    val palette = LocalNothingPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceCard,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = if (rules.mode == LudoMode.CLASSICAL) "Classical Ludo" else "Alpha · ${(rules.alphaSubtype ?: LudoAlphaSubtype.DYNAMIC_ARENA).label}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = palette.inkPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (rules.mode == LudoMode.CLASSICAL) rules.mode.description
                    else (rules.alphaSubtype ?: LudoAlphaSubtype.DYNAMIC_ARENA).description,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkSecondary
                )
                Text(
                    text = "Rules: ${rules.summaryBadges().joinToString(" · ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.inkPrimary
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("CLOSE", style = MaterialTheme.typography.labelMedium, color = palette.nothingRedText)
            }
        }
    )
}
