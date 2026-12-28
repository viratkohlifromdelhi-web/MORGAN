package com.example.ludo

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class LudoSeatPalette(
    val primary: Color,
    val dark: Color,
    val highlight: Color,
    val softTint: Color,
    val yardOuter: Color
)

@Immutable
enum class LudoBoardTheme(
    val wire: String,
    val displayName: String,
    val subtitle: String,
    val isDarkBoard: Boolean,
    val frameOuterStart: Color,
    val frameOuterEnd: Color,
    val innerBezel: Color,
    val tileFill: Color,
    val starTileFill: Color,
    val gridStroke: Color,
    val yardInnerBg: Color,
    val nestFill: Color,
    val starTint: Color,
    val centerCrownColor: Color,
    val centerBg: Color,
    val screenBgTop: Color,
    val screenBgBottom: Color,
    val hudCardBg: Color,
    val hudBorder: Color,
    val accentGold: Color,
    val redSeat: LudoSeatPalette,
    val greenSeat: LudoSeatPalette,
    val yellowSeat: LudoSeatPalette,
    val blueSeat: LudoSeatPalette,
    val purpleSeat: LudoSeatPalette,
    val orangeSeat: LudoSeatPalette
) {
    ROYAL_CLASSIC(
        wire = "royal_classic",
        displayName = "Royal Classic",
        subtitle = "Walnut & Ivory",
        isDarkBoard = false,
        frameOuterStart = Color(0xFF5A331C),
        frameOuterEnd = Color(0xFF2B160A),
        innerBezel = Color(0xFFD9B262),
        tileFill = Color(0xFFFAF5EA),
        starTileFill = Color(0xFFF3E7CC),
        gridStroke = Color(0xFFD5C5AA),
        yardInnerBg = Color(0xFFFDFBF6),
        nestFill = Color(0xFFF7F0E2),
        starTint = Color(0xFFC9922A),
        centerCrownColor = Color(0xFFFFD15C),
        centerBg = Color(0xFF3E2414),
        screenBgTop = Color(0xFF1F130C),
        screenBgBottom = Color(0xFF120B07),
        hudCardBg = Color(0xFF2A1B12),
        hudBorder = Color(0xFF6B482C),
        accentGold = Color(0xFFE7B85C),
        redSeat = LudoSeatPalette(
            primary = Color(0xFFD9263E),
            dark = Color(0xFF8C1425),
            highlight = Color(0xFFFF7A8A),
            softTint = Color(0xFFFFE5E9),
            yardOuter = Color(0xFFC81E37)
        ),
        greenSeat = LudoSeatPalette(
            primary = Color(0xFF1B9A4C),
            dark = Color(0xFF0E602E),
            highlight = Color(0xFF6EE79B),
            softTint = Color(0xFFDCFCE7),
            yardOuter = Color(0xFF15803D)
        ),
        yellowSeat = LudoSeatPalette(
            primary = Color(0xFFEAB308),
            dark = Color(0xFFA16207),
            highlight = Color(0xFFFEF08A),
            softTint = Color(0xFFFEF9C3),
            yardOuter = Color(0xFFD99B06)
        ),
        blueSeat = LudoSeatPalette(
            primary = Color(0xFF2563EB),
            dark = Color(0xFF1E3A8A),
            highlight = Color(0xFF93C5FD),
            softTint = Color(0xFFDBEAFE),
            yardOuter = Color(0xFF1D4ED8)
        ),
        purpleSeat = LudoSeatPalette(
            primary = Color(0xFF9333EA),
            dark = Color(0xFF581C87),
            highlight = Color(0xFFD8B4FE),
            softTint = Color(0xFFF3E8FF),
            yardOuter = Color(0xFF7E22CE)
        ),
        orangeSeat = LudoSeatPalette(
            primary = Color(0xFFEA580C),
            dark = Color(0xFF9A3412),
            highlight = Color(0xFFFDBA74),
            softTint = Color(0xFFFFEDD5),
            yardOuter = Color(0xFFC2410C)
        )
    ),
    OBSIDIAN_NEON(
        wire = "obsidian_neon",
        displayName = "Obsidian Neon",
        subtitle = "Noir Dark Arena",
        isDarkBoard = true,
        frameOuterStart = Color(0xFF1E243B),
        frameOuterEnd = Color(0xFF0A0D16),
        innerBezel = Color(0xFF38BDF8),
        tileFill = Color(0xFF151926),
        starTileFill = Color(0xFF1E253A),
        gridStroke = Color(0xFF2B3450),
        yardInnerBg = Color(0xFF101420),
        nestFill = Color(0xFF1A2033),
        starTint = Color(0xFF7DD3FC),
        centerCrownColor = Color(0xFFFDE047),
        centerBg = Color(0xFF0B0E17),
        screenBgTop = Color(0xFF0C101C),
        screenBgBottom = Color(0xFF06080F),
        hudCardBg = Color(0xFF131827),
        hudBorder = Color(0xFF2E3C5E),
        accentGold = Color(0xFF38BDF8),
        redSeat = LudoSeatPalette(
            primary = Color(0xFFFF2E63),
            dark = Color(0xFF9F1239),
            highlight = Color(0xFFFF85A2),
            softTint = Color(0xFF3A1525),
            yardOuter = Color(0xFFE11D48)
        ),
        greenSeat = LudoSeatPalette(
            primary = Color(0xFF00E676),
            dark = Color(0xFF047857),
            highlight = Color(0xFF86EFAC),
            softTint = Color(0xFF103229),
            yardOuter = Color(0xFF059669)
        ),
        yellowSeat = LudoSeatPalette(
            primary = Color(0xFFFFD600),
            dark = Color(0xFFB45309),
            highlight = Color(0xFFFEF08A),
            softTint = Color(0xFF362D12),
            yardOuter = Color(0xFFCA8A04)
        ),
        blueSeat = LudoSeatPalette(
            primary = Color(0xFF38BDF8),
            dark = Color(0xFF0369A1),
            highlight = Color(0xFFBAE6FD),
            softTint = Color(0xFF112A3E),
            yardOuter = Color(0xFF0284C7)
        ),
        purpleSeat = LudoSeatPalette(
            primary = Color(0xFFC084FC),
            dark = Color(0xFF6B21A8),
            highlight = Color(0xFFE9D5FF),
            softTint = Color(0xFF2B153E),
            yardOuter = Color(0xFF9333EA)
        ),
        orangeSeat = LudoSeatPalette(
            primary = Color(0xFFFB923C),
            dark = Color(0xFF9A3412),
            highlight = Color(0xFFFED7AA),
            softTint = Color(0xFF3A1E0E),
            yardOuter = Color(0xFFEA580C)
        )
    ),
    EMERALD_PARLOR(
        wire = "emerald_parlor",
        displayName = "Emerald Parlor",
        subtitle = "Velvet & Brass",
        isDarkBoard = false,
        frameOuterStart = Color(0xFF12463A),
        frameOuterEnd = Color(0xFF07211B),
        innerBezel = Color(0xFFD8B467),
        tileFill = Color(0xFFF3EEE2),
        starTileFill = Color(0xFFE9E0C8),
        gridStroke = Color(0xFFC5B99E),
        yardInnerBg = Color(0xFFFAF6ED),
        nestFill = Color(0xFFEFE7D5),
        starTint = Color(0xFFB88A32),
        centerCrownColor = Color(0xFFF5D076),
        centerBg = Color(0xFF0B2E26),
        screenBgTop = Color(0xFF0C2B24),
        screenBgBottom = Color(0xFF061713),
        hudCardBg = Color(0xFF10342C),
        hudBorder = Color(0xFF8F743D),
        accentGold = Color(0xFFD8B467),
        redSeat = LudoSeatPalette(
            primary = Color(0xFFB91C3A),
            dark = Color(0xFF701023),
            highlight = Color(0xFFFDA4AF),
            softTint = Color(0xFFFDE8EC),
            yardOuter = Color(0xFF9F1239)
        ),
        greenSeat = LudoSeatPalette(
            primary = Color(0xFF0F766E),
            dark = Color(0xFF115E59),
            highlight = Color(0xFF5EEAD4),
            softTint = Color(0xFFCCFBF1),
            yardOuter = Color(0xFF0D635C)
        ),
        yellowSeat = LudoSeatPalette(
            primary = Color(0xFFD49724),
            dark = Color(0xFF8C5D0E),
            highlight = Color(0xFFFDE68A),
            softTint = Color(0xFFFEF3C7),
            yardOuter = Color(0xFFB97D16)
        ),
        blueSeat = LudoSeatPalette(
            primary = Color(0xFF1E40AF),
            dark = Color(0xFF172554),
            highlight = Color(0xFF93C5FD),
            softTint = Color(0xFFE0E7FF),
            yardOuter = Color(0xFF1D3A94)
        ),
        purpleSeat = LudoSeatPalette(
            primary = Color(0xFF7E22CE),
            dark = Color(0xFF4C1D95),
            highlight = Color(0xFFD8B4FE),
            softTint = Color(0xFFF3E8FF),
            yardOuter = Color(0xFF6B21A8)
        ),
        orangeSeat = LudoSeatPalette(
            primary = Color(0xFFD97706),
            dark = Color(0xFF92400E),
            highlight = Color(0xFFFCD34D),
            softTint = Color(0xFFFEF3C7),
            yardOuter = Color(0xFFB45309)
        )
    ),
    CLASSIC_ARENA(
        wire = "classic_arena",
        displayName = "Classic Arena",
        subtitle = "Center Dice",
        isDarkBoard = false,
        frameOuterStart = Color(0xFF143D7A),
        frameOuterEnd = Color(0xFF0B234D),
        innerBezel = Color(0xFFE5C158),
        tileFill = Color(0xFFFFFFFF),
        starTileFill = Color(0xFFFFFFFF),
        gridStroke = Color(0xFF555555),
        yardInnerBg = Color(0xFFFFFFFF),
        nestFill = Color(0xFFFFFFFF),
        starTint = Color(0xFF666666),
        centerCrownColor = Color(0xFFFFD54F),
        centerBg = Color(0xFFFFFFFF),
        screenBgTop = Color(0xFF0F2B5B),
        screenBgBottom = Color(0xFF104C64),
        hudCardBg = Color(0xFF153B7A),
        hudBorder = Color(0xFFE5C158),
        accentGold = Color(0xFFE5C158),
        redSeat = LudoSeatPalette(
            primary = Color(0xFFD91E18),
            dark = Color(0xFF8F110D),
            highlight = Color(0xFFFF7A75),
            softTint = Color(0xFFFDECEC),
            yardOuter = Color(0xFFD91E18)
        ),
        greenSeat = LudoSeatPalette(
            primary = Color(0xFF009944),
            dark = Color(0xFF00642C),
            highlight = Color(0xFF5AE896),
            softTint = Color(0xFFE8FBF0),
            yardOuter = Color(0xFF009944)
        ),
        yellowSeat = LudoSeatPalette(
            primary = Color(0xFFC9A408),
            dark = Color(0xFF856B00),
            highlight = Color(0xFFFFE76B),
            softTint = Color(0xFFFFFBE6),
            yardOuter = Color(0xFFB59405)
        ),
        blueSeat = LudoSeatPalette(
            primary = Color(0xFF22A7F0),
            dark = Color(0xFF0E6FA6),
            highlight = Color(0xFF8AD8FF),
            softTint = Color(0xFFEBF7FF),
            yardOuter = Color(0xFF22A7F0)
        ),
        purpleSeat = LudoSeatPalette(
            primary = Color(0xFF9B59B6),
            dark = Color(0xFF5B2C6F),
            highlight = Color(0xFFD7BDE2),
            softTint = Color(0xFFF5EEF8),
            yardOuter = Color(0xFF8E44AD)
        ),
        orangeSeat = LudoSeatPalette(
            primary = Color(0xFFF39C12),
            dark = Color(0xFFB9770E),
            highlight = Color(0xFFFAD7A0),
            softTint = Color(0xFFFEF5E7),
            yardOuter = Color(0xFFE67E22)
        )
    );

    fun seatPalette(seat: Int): LudoSeatPalette = when (seat) {
        0 -> redSeat
        1 -> greenSeat
        2 -> yellowSeat
        3 -> blueSeat
        4 -> purpleSeat
        5 -> orangeSeat
        else -> blueSeat
    }

    companion object {
        fun fromWire(raw: String?): LudoBoardTheme =
            entries.firstOrNull { it.wire.equals(raw, ignoreCase = true) } ?: ROYAL_CLASSIC
    }
}

object LudoBoardThemePrefs {
    private const val PREFS_NAME = "morgan_ludo_board_theme_prefs"
    private const val KEY_THEME = "selected_board_theme"

    @Volatile
    private var prefs: SharedPreferences? = null

    private val _selectedTheme = MutableStateFlow(LudoBoardTheme.ROYAL_CLASSIC)
    val selectedTheme: StateFlow<LudoBoardTheme> = _selectedTheme.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val appContext = context.applicationContext
        val sp = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        val saved = sp.getString(KEY_THEME, null)
        _selectedTheme.value = LudoBoardTheme.fromWire(saved)
    }

    fun setTheme(theme: LudoBoardTheme) {
        _selectedTheme.value = theme
        prefs?.edit()?.putString(KEY_THEME, theme.wire)?.apply()
    }

    fun cycleTheme(): LudoBoardTheme {
        val entries = LudoBoardTheme.entries
        val next = entries[(entries.indexOf(_selectedTheme.value) + 1) % entries.size]
        setTheme(next)
        return next
    }
}

/**
 * 4 visual mini-board preview cards arranged in a clean 2x2 grid for choosing
 * Royal Classic, Obsidian Neon, Emerald Parlor, or Classic Arena (Center Dice).
 */
@Composable
fun LudoBoardThemeSelectorRow(
    selectedTheme: LudoBoardTheme,
    onSelectTheme: (LudoBoardTheme) -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = remember { LudoBoardTheme.entries.chunked(2) }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        rows.forEach { rowThemes ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowThemes.forEach { theme ->
                    val selected = theme == selectedTheme
                    LudoBoardThemePreviewCard(
                        theme = theme,
                        selected = selected,
                        onClick = { onSelectTheme(theme) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rowThemes.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun LudoBoardThemePreviewCard(
    theme: LudoBoardTheme,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor by animateColorAsState(
        targetValue = if (selected) theme.accentGold else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        label = "board_theme_border"
    )
    Surface(
        modifier = modifier
            .testTag("ludo_theme_card_${theme.wire}")
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) {
            theme.hudCardBg.copy(alpha = 0.96f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
        shadowElevation = if (selected) 6.dp else 1.dp
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            ) {
                MiniLudoBoardPreview(
                    theme = theme,
                    modifier = Modifier.fillMaxSize()
                )
                if (selected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(3.dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(theme.accentGold)
                            .border(1.5.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Selected theme",
                            tint = Color(0xFF14110B),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = theme.displayName,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Text(
                text = theme.subtitle,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = if (selected) theme.accentGold else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun MiniLudoBoardPreview(
    theme: LudoBoardTheme,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val outerR = w * 0.14f

        // Outer wooden/obsidian/velvet frame
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(theme.frameOuterStart, theme.frameOuterEnd),
                start = Offset.Zero,
                end = Offset(w, h)
            ),
            cornerRadius = CornerRadius(outerR, outerR)
        )

        val pad = w * 0.075f
        val innerSize = w - pad * 2f
        val innerTopLeft = Offset(pad, pad)

        // Inner board field
        drawRoundRect(
            color = theme.tileFill,
            topLeft = innerTopLeft,
            size = Size(innerSize, innerSize),
            cornerRadius = CornerRadius(outerR * 0.55f, outerR * 0.55f)
        )

        val cell = innerSize / 15f

        // Subtle cross-path grid lines
        for (i in 0..15) {
            val pos = pad + i * cell
            if (i in 6..9) {
                drawLine(theme.gridStroke, Offset(pos, pad), Offset(pos, pad + innerSize), strokeWidth = 0.7f)
                drawLine(theme.gridStroke, Offset(pad, pos), Offset(pad + innerSize, pos), strokeWidth = 0.7f)
            }
        }

        // Home stretches
        drawRect(theme.redSeat.primary.copy(alpha = 0.85f), Offset(pad + 7 * cell, pad + 9 * cell), Size(cell, 5 * cell))
        drawRect(theme.greenSeat.primary.copy(alpha = 0.85f), Offset(pad + 1 * cell, pad + 7 * cell), Size(5 * cell, cell))
        drawRect(theme.yellowSeat.primary.copy(alpha = 0.85f), Offset(pad + 7 * cell, pad + 1 * cell), Size(cell, 5 * cell))
        drawRect(theme.blueSeat.primary.copy(alpha = 0.85f), Offset(pad + 9 * cell, pad + 7 * cell), Size(5 * cell, cell))

        // 4 color yards
        val yards = listOf(
            Triple(0, 9, theme.redSeat),
            Triple(0, 0, theme.greenSeat),
            Triple(9, 0, theme.yellowSeat),
            Triple(9, 9, theme.blueSeat)
        )
        yards.forEach { (col, row, pal) ->
            val x = pad + col * cell
            val y = pad + row * cell
            val ySize = 6 * cell
            drawRoundRect(
                color = pal.yardOuter,
                topLeft = Offset(x, y),
                size = Size(ySize, ySize),
                cornerRadius = CornerRadius(cell * 0.6f, cell * 0.6f)
            )
            val innerInset = cell * 0.95f
            drawRoundRect(
                color = theme.yardInnerBg,
                topLeft = Offset(x + innerInset, y + innerInset),
                size = Size(ySize - innerInset * 2f, ySize - innerInset * 2f),
                cornerRadius = CornerRadius(cell * 0.45f, cell * 0.45f)
            )
            // 4 tiny jewel dots
            val offsets = listOf(1.9f to 1.9f, 4.1f to 1.9f, 1.9f to 4.1f, 4.1f to 4.1f)
            offsets.forEach { (dx, dy) ->
                drawCircle(
                    color = pal.primary,
                    radius = cell * 0.52f,
                    center = Offset(x + dx * cell, y + dy * cell)
                )
            }
        }

        // Center sanctuary triangles + gold medallion
        val cx = pad + 7.5f * cell
        val cy = pad + 7.5f * cell
        val tl = Offset(pad + 6 * cell, pad + 6 * cell)
        val tr = Offset(pad + 9 * cell, pad + 6 * cell)
        val bl = Offset(pad + 6 * cell, pad + 9 * cell)
        val br = Offset(pad + 9 * cell, pad + 9 * cell)
        val center = Offset(cx, cy)

        fun tri(a: Offset, b: Offset, color: Color) {
            val path = Path().apply {
                moveTo(a.x, a.y)
                lineTo(b.x, b.y)
                lineTo(center.x, center.y)
                close()
            }
            drawPath(path, color)
        }
        tri(bl, br, theme.redSeat.primary)
        tri(tl, bl, theme.greenSeat.primary)
        tri(tl, tr, theme.yellowSeat.primary)
        tri(tr, br, theme.blueSeat.primary)
        if (theme != LudoBoardTheme.CLASSIC_ARENA) {
            drawCircle(theme.centerBg, radius = cell * 0.72f, center = center)
            drawCircle(theme.centerCrownColor, radius = cell * 0.42f, center = center)
        } else {
            // Subtle bottom center-dice dock hint on the Classic Arena mini preview
            val dockH = cell * 1.9f
            val dockW = innerSize * 0.62f
            val dockLeft = pad + (innerSize - dockW) / 2f
            val dockTop = pad + innerSize - dockH * 0.85f
            drawRoundRect(
                color = Color(0xFF153B7A),
                topLeft = Offset(dockLeft, dockTop),
                size = Size(dockW, dockH),
                cornerRadius = CornerRadius(cell * 0.45f, cell * 0.45f)
            )
            drawRoundRect(
                color = Color(0xFFE5C158),
                topLeft = Offset(dockLeft, dockTop),
                size = Size(dockW, dockH),
                cornerRadius = CornerRadius(cell * 0.45f, cell * 0.45f),
                style = Stroke(width = 1.4f)
            )
            val diceS = dockH * 0.92f
            drawRoundRect(
                color = Color(0xFFF6E9E4),
                topLeft = Offset(cx - diceS / 2f, dockTop - cell * 0.15f),
                size = Size(diceS, diceS),
                cornerRadius = CornerRadius(cell * 0.35f, cell * 0.35f)
            )
            drawCircle(
                color = Color(0xFFC9A408),
                radius = diceS * 0.24f,
                center = Offset(cx, dockTop - cell * 0.15f + diceS / 2f)
            )
        }

        // Inner gold/neon trim
        drawRoundRect(
            color = theme.innerBezel.copy(alpha = 0.85f),
            topLeft = innerTopLeft,
            size = Size(innerSize, innerSize),
            cornerRadius = CornerRadius(outerR * 0.55f, outerR * 0.55f),
            style = Stroke(width = 1.6f)
        )
    }
}

/**
 * Compact mid-match board theme switcher card overlay — lets players swap boards live
 * without interrupting turns or animations.
 */
@Composable
fun LudoBoardThemePickerOverlay(
    selectedTheme: LudoBoardTheme,
    onSelectTheme: (LudoBoardTheme) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    androidx.activity.compose.BackHandler(enabled = true, onBack = onDismiss)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(24.dp),
            color = colors.surface,
            shadowElevation = 18.dp
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Palette,
                            contentDescription = null,
                            tint = colors.accentGold,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Choose Ludo Board",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Switches live without interrupting the match",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("ludo_theme_picker_close")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close board themes",
                            tint = colors.textSecondary
                        )
                    }
                }

                LudoBoardThemeSelectorRow(
                    selectedTheme = selectedTheme,
                    onSelectTheme = { picked ->
                        onSelectTheme(picked)
                        onDismiss()
                    }
                )
            }
        }
    }
}
