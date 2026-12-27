package com.example.chess

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FeedbackManager
import com.example.ui.components.CopyableErrorBanner
import com.example.ui.components.GradientActionButton
import com.example.ui.components.MorganPillButton
import com.example.ui.components.MorganTonalCard
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.morganDisplayFont

/**
 * Friends-only 2-player Chess lobby inside Morgan's unified 4-game Games Hub.
 * Strictly multiplayer with friends (no bot/AI mode).
 */
@Composable
fun ChessLobbySection(
    lobbyState: ChessLobbyUiState,
    onSelectTimeControl: (ChessTimeControl) -> Unit,
    onSelectTheme: (ChessBoardTheme) -> Unit,
    onSelectPreferredSide: (ChessPreferredSide) -> Unit,
    onJoinCodeChanged: (String) -> Unit,
    onCreateRoom: () -> Unit,
    onStartLocalPassAndPlay: () -> Unit = {},
    onJoinRoom: (String) -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val context = LocalContext.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (lobbyState.errorMessage != null) {
            CopyableErrorBanner(
                message = lobbyState.errorMessage,
                title = "Chess Room Notice",
                onDismiss = onDismissError
            )
        }

        // 1. Time Control & Play-As Setup Card
        MorganTonalCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccessTime,
                        contentDescription = null,
                        tint = colors.accentGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Time Control",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = morganDisplayFont(),
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Surface(
                        shape = CircleShape,
                        color = colors.secondaryContainer
                    ) {
                        Text(
                            text = "Online & Local 2P",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            ),
                            color = colors.secondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                val rows = remember { ChessTimeControl.entries.chunked(3) }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { tc ->
                                val selected = lobbyState.selectedTimeControl == tc
                                Surface(
                                    onClick = {
                                        FeedbackManager.playUiTap()
                                        onSelectTimeControl(tc)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) colors.primary.copy(alpha = 0.18f) else colors.surfaceElevated,
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) colors.primary else colors.hairline.copy(alpha = 0.7f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .testTag("chess_tc_${tc.wire.lowercase()}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = if (tc.isUnlimited) "∞ Unlimited" else tc.label,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 12.sp
                                            ),
                                            color = if (selected) colors.primary else colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Play As Selector (White | Random | Black)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Play As",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ChessPreferredSide.entries.forEach { side ->
                            val selected = lobbyState.preferredSide == side
                            Surface(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onSelectPreferredSide(side)
                                },
                                shape = CircleShape,
                                color = if (selected) colors.primary else colors.surfaceElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) colors.primary else colors.hairline.copy(alpha = 0.7f)
                                ),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("chess_side_${side.wire.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    val dotColor = when (side) {
                                        ChessPreferredSide.WHITE -> Color(0xFFF6EFE4)
                                        ChessPreferredSide.BLACK -> Color(0xFF1F1A17)
                                        ChessPreferredSide.RANDOM -> colors.accentGold
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                            .border(0.8.dp, Color(0xFF6B5B4E), CircleShape)
                                    )
                                    Text(
                                        text = side.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (selected) colors.onPrimary else colors.textPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Curated Board Themes (Classic Green Neo default)
        MorganTonalCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Board Theme",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = morganDisplayFont(),
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary
                )
                ChessBoardTheme.entries.forEach { theme ->
                    val selected = lobbyState.selectedTheme == theme
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            ChessBoardThemePrefs.selectTheme(context, theme)
                            onSelectTheme(theme)
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) colors.surfaceElevated else colors.surface,
                        border = BorderStroke(
                            width = if (selected) 1.6.dp else 1.dp,
                            color = if (selected) theme.frameHairline else colors.hairline.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chess_theme_${theme.wire.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Mini 2x2 board preview with live Neo sprites
                            val whiteKnight = remember {
                                ChessPieceSpriteCache.getSprite(ChessPieceType.KNIGHT, ChessSide.WHITE, 96)
                            }
                            val blackKing = remember {
                                ChessPieceSpriteCache.getSprite(ChessPieceType.KING, ChessSide.BLACK, 96)
                            }
                            Column(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.2.dp, theme.frameHairline.copy(alpha = 0.75f), RoundedCornerShape(8.dp))
                            ) {
                                Row(modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(22.dp)
                                            .background(theme.lightSquare),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            bitmap = blackKing,
                                            contentDescription = null,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(1.5.dp)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(22.dp)
                                            .background(theme.darkSquare)
                                    )
                                }
                                Row(modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(22.dp)
                                            .background(theme.darkSquare),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            bitmap = whiteKnight,
                                            contentDescription = null,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(1.5.dp)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(22.dp)
                                            .background(theme.lightSquare)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = theme.label,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = theme.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                            if (selected) {
                                Surface(
                                    shape = CircleShape,
                                    color = colors.primary.copy(alpha = 0.18f)
                                ) {
                                    Text(
                                        text = "ACTIVE",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 10.sp
                                        ),
                                        color = colors.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Create Room Primary CTA
        GradientActionButton(
            text = if (lobbyState.isBusy) "Creating Chess Room…" else "Create Chess Room",
            enabled = !lobbyState.isBusy,
            onClick = {
                FeedbackManager.playUiTap()
                onCreateRoom()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("chess_create_room_button")
        )

        // 3b. Offline Local Pass & Play (2P same phone)
        Surface(
            onClick = {
                FeedbackManager.playUiTap()
                onStartLocalPassAndPlay()
            },
            shape = RoundedCornerShape(26.dp),
            color = colors.primaryContainer.copy(alpha = 0.65f),
            border = BorderStroke(1.2.dp, colors.primary.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("chess_local_pass_play_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Groups,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Pass & Play Offline (2P · Same Phone)",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // 4. Join by Code Card
        MorganTonalCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Join Friend's Chess Room",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = morganDisplayFont(),
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = lobbyState.joinCodeInput,
                        onValueChange = onJoinCodeChanged,
                        placeholder = { Text("4-digit code (e.g. 4829)") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        textStyle = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 6.sp
                        ),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Go
                        ),
                        keyboardActions = KeyboardActions(
                            onGo = {
                                if (lobbyState.joinCodeInput.length == 4) onJoinRoom(lobbyState.joinCodeInput)
                            }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primary,
                            unfocusedBorderColor = colors.hairline.copy(alpha = 0.75f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chess_join_code_input")
                    )
                    MorganPillButton(
                        text = "Join",
                        enabled = !lobbyState.isBusy && lobbyState.joinCodeInput.length == 4,
                        onClick = { onJoinRoom(lobbyState.joinCodeInput) },
                        height = 52.dp,
                        modifier = Modifier.testTag("chess_join_room_button")
                    )
                }
            }
        }

        // 5. Live Open Joinable Chess Rooms
        if (lobbyState.openRooms.isNotEmpty()) {
            MorganTonalCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null,
                            tint = colors.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Open Friend Tables (${lobbyState.openRooms.size})",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = morganDisplayFont(),
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.textPrimary
                        )
                    }
                    lobbyState.openRooms.forEach { open ->
                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                onJoinRoom(open.roomCode)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = colors.surfaceElevated,
                            border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${open.hostName} · #${open.roomCode}",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${open.timeControl.label} · Join as ${open.hostSide.opposite.label}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = colors.primary
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Login,
                                            contentDescription = "Join table",
                                            tint = colors.onPrimary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "Join",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                            color = colors.onPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
