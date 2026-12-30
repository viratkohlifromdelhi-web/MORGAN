package com.example.strikepitch

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FeedbackManager
import com.example.ui.components.GradientActionButton
import com.example.ui.components.MorganTonalCard
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.morganDisplayFont

/**
 * Native Morgan Games Hub lobby section for **Strike Pitch** (Football Air Hockey).
 * Supports 1P vs 4-tier AI, 2-phone RTDB online rooms, 4 match formats (FT3/FT5/FT7/90s+Golden Goal),
 * 3 stadium arenas with physics gimmicks, Top-5 clubs + Custom Kit builder, and Arcade Power-Ups.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StrikePitchLobbySection(
    onLaunch: (StrikePitchLaunchConfig) -> Unit,
    lobbyState: StrikePitchLobbyUiState = StrikePitchLobbyUiState(),
    onJoinCodeChanged: (String) -> Unit = {},
    onCreateOnlineRoom: (
        stadium: StrikePitchStadium,
        matchFormat: StrikePitchMatchFormat,
        p1Club: StrikePitchClub,
        p2Club: StrikePitchClub,
        p1Kit: StrikePitchKitStyle,
        p2Kit: StrikePitchKitStyle,
        powerUps: Boolean
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onJoinOnlineRoom: (
        code: String,
        preferredClub: StrikePitchClub,
        preferredKit: StrikePitchKitStyle
    ) -> Unit = { _, _, _ -> },
    onDismissOnlineError: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    var selectedStadium by rememberSaveable { mutableStateOf(StrikePitchStadium.CHAMPIONS) }
    var selectedFormat by rememberSaveable { mutableStateOf(StrikePitchMatchFormat.FIRST_TO_5) }
    var selectedDifficulty by rememberSaveable { mutableStateOf(StrikePitchDifficulty.PRO) }
    var p1Club by rememberSaveable { mutableStateOf(StrikePitchClub.REAL_MADRID) }
    var p2Club by rememberSaveable { mutableStateOf(StrikePitchClub.BARCELONA) }
    var customTag by rememberSaveable { mutableStateOf("MRG") }
    var customPaletteIndex by rememberSaveable { mutableIntStateOf(0) }
    var powerUpsEnabled by rememberSaveable { mutableStateOf(true) }

    val customPalette = STRIKE_CUSTOM_KIT_PALETTES[customPaletteIndex.coerceIn(0, STRIKE_CUSTOM_KIT_PALETTES.lastIndex)]
    val p1Kit = remember(p1Club, customTag, customPalette) {
        StrikePitchKitStyle.fromClub(
            club = p1Club,
            customTag = customTag,
            customPrimaryHex = customPalette.first,
            customSecondaryHex = customPalette.second
        )
    }
    val p2Kit = remember(p2Club) { StrikePitchKitStyle.fromClub(p2Club) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Hero Pitch Overview Card
        MorganTonalCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.primaryContainer)
                            .border(1.dp, colors.primary.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SportsSoccer,
                            contentDescription = "Strike Pitch",
                            tint = colors.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "STRIKE PITCH",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = morganDisplayFont(),
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Native 60fps air hockey · Spin shots, Dash meter & 2P Online",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("60fps Native", "2P Online Voice", "Dash & Spin", "Arcade Power-Ups").forEach { tag ->
                        Surface(
                            shape = CircleShape,
                            color = colors.surfaceElevated,
                            border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.65f))
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = colors.textSecondary,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // 2. Choose Your Club & Custom Kit Builder
        MorganTonalCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Choose Your Club",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = morganDisplayFont(),
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textPrimary
                    )
                    Text(
                        text = "${p1Kit.tag} vs ${p2Kit.tag}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = colors.primary
                    )
                }

                Text(
                    text = "Your Club (P1)",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textSecondary
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(StrikePitchClub.entries, key = { "p1_${it.code}" }) { club ->
                        val selected = p1Club == club
                        val chipPrimary = if (club == StrikePitchClub.CUSTOM) customPalette.first else club.primaryHex
                        val chipSecondary = if (club == StrikePitchClub.CUSTOM) customPalette.second else club.secondaryHex
                        Surface(
                            onClick = {
                                FeedbackManager.playUiSelect()
                                p1Club = club
                            },
                            shape = CircleShape,
                            color = if (selected) Color(chipPrimary).copy(alpha = 0.20f) else colors.surfaceElevated,
                            border = BorderStroke(
                                width = if (selected) 1.6.dp else 1.dp,
                                color = if (selected) Color(chipPrimary) else colors.hairline.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("strike_p1_club_${club.code}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color(chipPrimary))
                                        .border(1.5.dp, Color(chipSecondary), CircleShape)
                                )
                                Text(
                                    text = if (club == StrikePitchClub.CUSTOM) "Custom (${p1Kit.tag})" else club.displayName,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (selected) colors.textPrimary else colors.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                if (p1Club == StrikePitchClub.CUSTOM) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceElevated,
                        border = BorderStroke(1.dp, Color(customPalette.first).copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = customTag,
                                    onValueChange = { raw ->
                                        customTag = raw.uppercase().filter { it.isLetterOrDigit() }.take(3)
                                    },
                                    singleLine = true,
                                    label = { Text("3-Letter Tag") },
                                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .width(126.dp)
                                        .testTag("strike_custom_kit_tag_input")
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    items(
                                        count = STRIKE_CUSTOM_KIT_PALETTES.size,
                                        key = { idx -> "kit_palette_$idx" },
                                        contentType = { "kit_palette" }
                                    ) { idx ->
                                        val pair = STRIKE_CUSTOM_KIT_PALETTES[idx]
                                        val isPicked = customPaletteIndex == idx
                                        Surface(
                                            onClick = {
                                                FeedbackManager.playUiTap()
                                                customPaletteIndex = idx
                                            },
                                            shape = CircleShape,
                                            color = Color.Transparent,
                                            border = if (isPicked) BorderStroke(2.dp, colors.primary) else null,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("strike_custom_palette_$idx")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(pair.first))
                                                        .border(2.5.dp, Color(pair.second), CircleShape)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "Opponent Club (P2 / AI)",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textSecondary
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(StrikePitchClub.standardClubs, key = { "p2_${it.code}" }) { club ->
                        val selected = p2Club == club
                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                p2Club = club
                            },
                            shape = CircleShape,
                            color = if (selected) Color(club.primaryHex).copy(alpha = 0.20f) else colors.surfaceElevated,
                            border = BorderStroke(
                                width = if (selected) 1.6.dp else 1.dp,
                                color = if (selected) Color(club.primaryHex) else colors.hairline.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("strike_p2_club_${club.code}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color(club.primaryHex))
                                        .border(1.5.dp, Color(club.secondaryHex), CircleShape)
                                )
                                Text(
                                    text = club.displayName,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (selected) colors.textPrimary else colors.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Online 2-Player Match (2 Different Phones)
        MorganTonalCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Online 2-Player (2 Phones)",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = morganDisplayFont(),
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Play live with Agora Voice, Room DJ & chat on two separate phones",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }

                if (!lobbyState.errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.danger.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = lobbyState.errorMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onDismissOnlineError,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss error",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                GradientActionButton(
                    text = if (lobbyState.isLoading) "Creating Room..." else "Create Online Room · ${p1Kit.tag} (${selectedFormat.shortBadge})",
                    onClick = {
                        if (!lobbyState.isLoading) {
                            FeedbackManager.playUiSelect()
                            onCreateOnlineRoom(
                                selectedStadium,
                                selectedFormat,
                                p1Club,
                                p2Club,
                                p1Kit,
                                p2Kit,
                                powerUpsEnabled
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("strike_pitch_create_room_button")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = lobbyState.joinCodeInput,
                        onValueChange = onJoinCodeChanged,
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = "4-DIGIT CODE",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary.copy(alpha = 0.7f)
                            )
                        },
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
                                if (!lobbyState.isLoading && lobbyState.joinCodeInput.length == 4) {
                                    onJoinOnlineRoom(lobbyState.joinCodeInput, p1Club, p1Kit)
                                }
                            }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primary,
                            unfocusedBorderColor = colors.hairline,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("strike_pitch_join_code_input")
                    )

                    Button(
                        onClick = {
                            FeedbackManager.playUiSelect()
                            onJoinOnlineRoom(lobbyState.joinCodeInput, p1Club, p1Kit)
                        },
                        enabled = !lobbyState.isLoading && lobbyState.joinCodeInput.length == 4,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary
                        ),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("strike_pitch_join_room_button")
                    ) {
                        if (lobbyState.isLoading) {
                            CircularProgressIndicator(
                                color = colors.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = "Join",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }

        // 4. Stadium, Match Format & AI Difficulty Selector Card
        MorganTonalCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Stadium Arena",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = morganDisplayFont(),
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StrikePitchStadium.entries.forEach { stadium ->
                        val selected = selectedStadium == stadium
                        Surface(
                            onClick = {
                                FeedbackManager.playUiSelect()
                                selectedStadium = stadium
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) colors.primary.copy(alpha = 0.16f) else colors.surfaceElevated,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) colors.primary else colors.hairline.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 64.dp)
                                .testTag("strike_stadium_${stadium.wire}")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color(stadium.turfHex))
                                        .border(2.dp, Color(stadium.accentHex), CircleShape)
                                )
                                Text(
                                    text = stadium.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    ),
                                    color = if (selected) colors.primary else colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "${selectedStadium.tagline} · ${selectedStadium.gimmickHint}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(selectedStadium.accentHex)
                )

                Text(
                    text = "Match Format",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StrikePitchMatchFormat.entries.forEach { fmt ->
                        val selected = selectedFormat == fmt
                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                selectedFormat = fmt
                            },
                            shape = CircleShape,
                            color = if (selected) colors.primary else colors.surfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                if (selected) colors.primary else colors.hairline.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("strike_format_${fmt.wire}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = fmt.shortBadge,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    ),
                                    color = if (selected) colors.onPrimary else colors.textPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "AI Difficulty (1P)",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StrikePitchDifficulty.entries.forEach { tier ->
                        val selected = selectedDifficulty == tier
                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                selectedDifficulty = tier
                            },
                            shape = CircleShape,
                            color = if (selected) colors.primary else colors.surfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                if (selected) colors.primary else colors.hairline.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("strike_diff_${tier.wire}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = tier.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    ),
                                    color = if (selected) colors.onPrimary else colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = colors.accentGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Arcade Power-Ups",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Giant Striker · Ice Freeze · Goal Wall · Turbo Shot",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                    Switch(
                        checked = powerUpsEnabled,
                        onCheckedChange = { enabled ->
                            FeedbackManager.playUiTap()
                            powerUpsEnabled = enabled
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onPrimary,
                            checkedTrackColor = colors.primary
                        ),
                        modifier = Modifier.testTag("strike_powerups_switch")
                    )
                }
            }
        }

        // 5. Instant 1P Kickoff CTA
        GradientActionButton(
            text = "Kickoff · ${p1Kit.tag} vs ${p2Kit.tag} (${selectedFormat.shortBadge})",
            onClick = {
                FeedbackManager.playUiSelect()
                onLaunch(
                    StrikePitchLaunchConfig(
                        mode = StrikePitchMode.SOLO_AI,
                        difficulty = selectedDifficulty,
                        matchFormat = selectedFormat,
                        stadium = selectedStadium,
                        p1Club = p1Club,
                        p2Club = p2Club,
                        p1Kit = p1Kit,
                        p2Kit = p2Kit,
                        powerUpsEnabled = powerUpsEnabled,
                        autoStart = true
                    )
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("strike_pitch_play_1p_button")
        )

        // 5b. Instant Local 2P Split-Screen Kickoff (Same Phone)
        Surface(
            onClick = {
                FeedbackManager.playUiSelect()
                onLaunch(
                    StrikePitchLaunchConfig(
                        mode = StrikePitchMode.LOCAL_2P,
                        difficulty = selectedDifficulty,
                        matchFormat = selectedFormat,
                        stadium = selectedStadium,
                        p1Club = p1Club,
                        p2Club = p2Club,
                        p1Kit = p1Kit,
                        p2Kit = p2Kit,
                        powerUpsEnabled = powerUpsEnabled,
                        autoStart = true
                    )
                )
            },
            shape = RoundedCornerShape(26.dp),
            color = colors.primaryContainer.copy(alpha = 0.65f),
            border = BorderStroke(1.2.dp, colors.primary.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("strike_pitch_play_local_2p_button")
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
                    text = "Play Local 2P · Split Screen (${selectedFormat.shortBadge})",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
