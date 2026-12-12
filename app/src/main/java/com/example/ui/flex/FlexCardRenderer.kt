package com.example.ui.flex

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import androidx.annotation.ColorInt
import androidx.core.content.res.ResourcesCompat
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.example.R
import com.example.ui.components.MorganGifImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure offscreen 1080x1920 (9:16 Story-ratio) Android Canvas renderer for Neo-Brutalist Flex Cards.
 *
 * Renders pixel-exact PNG bitmaps strictly on [Dispatchers.Default] with zero ComposeView capture
 * lifecycle issues, guaranteeing WYSIWYG consistency between preview and downloaded/shared PNGs.
 */
object FlexCardRenderer {
    const val WIDTH = 1080
    const val HEIGHT = 1920

    private const val MARGIN_X = 88f
    private const val CARD_WIDTH = WIDTH - MARGIN_X * 2f
    private const val FOOTER_TOP = 1788f

    suspend fun renderToBitmap(
        context: Context,
        data: FlexCardData,
        palette: FlexCardPalette,
        showUsername: Boolean = true
    ): Bitmap {
        val avatarBitmap = loadCachedAvatarBitmap(context, data.avatarUrl)
        return withContext(Dispatchers.Default) {
            val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            val condensedBold = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            val sansBold = runCatching {
                ResourcesCompat.getFont(context, R.font.plus_jakarta_sans)
            }.getOrNull()?.let { Typeface.create(it, Typeface.BOLD) }
                ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            val monoBold = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)

            val fonts = FontSet(
                display = condensedBold,
                sans = sansBold,
                mono = monoBold
            )

            // 1. Background canvas + Neo-Brutalist graph grid, dashed brackets, sparkles
            drawBackgroundPattern(canvas, WIDTH.toFloat(), HEIGHT.toFloat(), palette)

            // 2. Top editorial pill tag (safe below Instagram Story header bar)
            drawBrutalistPill(
                canvas = canvas,
                centerX = WIDTH / 2f,
                centerY = 166f,
                text = data.topPillTag.uppercase(),
                textSize = 46f,
                typeface = fonts.display,
                fillColor = palette.cardSurface,
                textColor = palette.ink,
                borderColor = palette.border,
                shadowColor = palette.shadow,
                padH = 52f,
                padV = 22f,
                strokeWidth = 7.5f,
                shadowOffset = 10f
            )

            // 3. Giant ALL-CAPS condensed display headline
            drawGiantHeadline(
                canvas = canvas,
                text = data.headline.uppercase(),
                yBaseline = 532f,
                palette = palette,
                typeface = fonts.display
            )

            // 4. Playful tilted sticker stamp overlapping top-right of headline
            drawTiltedSticker(
                canvas = canvas,
                text = data.stickerText.uppercase(),
                centerX = 836f,
                centerY = 336f,
                rotationDeg = 6.2f,
                fillColor = palette.stickerFill,
                textColor = palette.stickerText,
                borderColor = palette.border,
                shadowColor = palette.shadow,
                typeface = fonts.display
            )

            // 5. Card-type specific body layout (strictly above safe footer zone)
            when (data) {
                is FlexCardData.ChessMatchFlex -> drawChessBody(canvas, data, palette, fonts)
                is FlexCardData.LudoMatchFlex -> drawLudoBody(canvas, data, palette, fonts, avatarBitmap)
                is FlexCardData.TabletopMatchFlex -> drawTabletopBody(canvas, data, palette, fonts, avatarBitmap)
                is FlexCardData.CareerProfileFlex -> drawCareerProfileBody(
                    canvas = canvas,
                    data = data,
                    palette = palette,
                    fonts = fonts,
                    avatarBitmap = avatarBitmap,
                    showUsername = showUsername
                )
            }

            // 6. Full-width bottom zine footer bar
            drawZineFooter(
                canvas = canvas,
                palette = palette,
                fonts = fonts,
                handle = data.playerHandle,
                showUsername = showUsername
            )

            bitmap
        }
    }

    private data class FontSet(
        val display: Typeface,
        val sans: Typeface,
        val mono: Typeface
    )

    private suspend fun loadCachedAvatarBitmap(context: Context, url: String): Bitmap? {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http")) return null
        return withTimeoutOrNull(750L) {
            runCatching {
                val loader = MorganGifImageLoader.get(context.applicationContext)
                val req = ImageRequest.Builder(context.applicationContext)
                    .data(cleanUrl)
                    .size(240, 240)
                    .precision(Precision.INEXACT)
                    .allowHardware(false)
                    .networkCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .build()
                val result = loader.execute(req)
                (result.drawable as? BitmapDrawable)?.bitmap
            }.getOrNull()
        }
    }

    // -------------------------------------------------------------------------
    // 1. CHESS POST-MATCH POSTER BODY (Matches Reference Sample Composition)
    // -------------------------------------------------------------------------
    private fun drawChessBody(
        canvas: Canvas,
        data: FlexCardData.ChessMatchFlex,
        palette: FlexCardPalette,
        fonts: FontSet
    ) {
        // Hero Accuracy & Opening Card
        val heroRect = RectF(MARGIN_X, 614f, WIDTH - MARGIN_X, 916f)
        drawBrutalistBox(
            canvas = canvas,
            rect = heroRect,
            fillColor = palette.heroFill,
            borderColor = palette.border,
            shadowColor = palette.shadow,
            cornerRadius = 28f,
            strokeWidth = 8f,
            shadowOffset = 14f
        )

        val accStr = String.format(java.util.Locale.US, "%.1f%%", data.accuracyPercent)
        val accPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.heroText
            typeface = fonts.display
            isFakeBoldText = true
            textSize = 132f
            letterSpacing = -0.03f
        }
        canvas.drawText(accStr, heroRect.left + 44f, heroRect.top + 168f, accPaint)

        val accSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.heroText
            typeface = fonts.sans
            isFakeBoldText = true
            textSize = 40f
            letterSpacing = 0.04f
        }
        canvas.drawText("ACCURACY", heroRect.left + 48f, heroRect.top + 232f, accSubPaint)

        // Right stacked pills: EST. ELO + ECO Opening
        val pillRightCenter = heroRect.right - 226f
        drawBrutalistPill(
            canvas = canvas,
            centerX = pillRightCenter,
            centerY = heroRect.top + 106f,
            text = "EST. ${data.estimatedElo} ELO",
            textSize = 34f,
            typeface = fonts.sans,
            fillColor = palette.secondaryFill,
            textColor = palette.secondaryText,
            borderColor = palette.border,
            shadowColor = palette.shadow,
            padH = 34f,
            padV = 18f,
            strokeWidth = 6f,
            shadowOffset = 8f,
            maxWidth = 396f
        )

        drawBrutalistPill(
            canvas = canvas,
            centerX = pillRightCenter,
            centerY = heroRect.top + 206f,
            text = data.openingEcoLabel.uppercase(),
            textSize = 27f,
            typeface = fonts.sans,
            fillColor = palette.cardSurface,
            textColor = palette.ink,
            borderColor = palette.border,
            shadowColor = palette.shadow,
            padH = 26f,
            padV = 18f,
            strokeWidth = 6f,
            shadowOffset = 8f,
            maxWidth = 404f
        )

        // Evaluation Advantage Graph Card
        val graphRect = RectF(MARGIN_X, 968f, WIDTH - MARGIN_X, 1324f)
        drawBrutalistBox(
            canvas = canvas,
            rect = graphRect,
            fillColor = palette.cardSurface,
            borderColor = palette.border,
            shadowColor = palette.shadow,
            cornerRadius = 28f,
            strokeWidth = 8f,
            shadowOffset = 14f
        )
        drawChessEvalGraph(canvas, graphRect, data.evalHistory, palette)

        // 4 Move Classification Pill Badges: !! Teal, ! Blue, ★ Green, ?? Red
        val badges = listOf(
            Triple("!! ${data.brilliantCount}", 0xFF1DB99A.toInt(), Color.WHITE),
            Triple("! ${data.greatCount}", 0xFF4A7BA7.toInt(), Color.WHITE),
            Triple("★ ${data.bestCount}", 0xFF7CB342.toInt(), Color.WHITE),
            Triple("?? ${data.blunderCount}", 0xFFE53935.toInt(), Color.WHITE)
        )
        val badgeGap = 24f
        val badgeWidth = (CARD_WIDTH - badgeGap * 3f) / 4f
        val badgeTop = 1380f
        val badgeBottom = 1488f
        badges.forEachIndexed { idx, (label, bg, fg) ->
            val left = MARGIN_X + idx * (badgeWidth + badgeGap)
            val rect = RectF(left, badgeTop, left + badgeWidth, badgeBottom)
            drawBrutalistBox(
                canvas = canvas,
                rect = rect,
                fillColor = bg,
                borderColor = palette.border,
                shadowColor = palette.shadow,
                cornerRadius = 54f,
                strokeWidth = 7f,
                shadowOffset = 10f
            )
            drawCenteredText(
                canvas = canvas,
                text = label,
                cx = rect.centerX(),
                cy = rect.centerY(),
                textSize = 48f,
                color = fg,
                typeface = fonts.display
            )
        }

        // Sharp-cornered Chrome Yellow Matchup Banner
        val matchupText = "${data.playerName.uppercase().take(10)} (${data.ratingDeltaLabel}) VS ${data.opponentName.uppercase().take(12)}"
        drawMatchupBanner(
            canvas = canvas,
            text = matchupText,
            top = 1554f,
            bottom = 1676f,
            palette = palette,
            fonts = fonts
        )
    }

    // -------------------------------------------------------------------------
    // 2. LUDO VICTORY POSTER BODY
    // -------------------------------------------------------------------------
    private fun drawLudoBody(
        canvas: Canvas,
        data: FlexCardData.LudoMatchFlex,
        palette: FlexCardPalette,
        fonts: FontSet,
        avatarBitmap: Bitmap?
    ) {
        // Hero Winner + Avatar + MVP Card
        val heroRect = RectF(MARGIN_X, 612f, WIDTH - MARGIN_X, 902f)
        drawBrutalistBox(
            canvas = canvas,
            rect = heroRect,
            fillColor = palette.heroFill,
            borderColor = palette.border,
            shadowColor = palette.shadow,
            cornerRadius = 28f,
            strokeWidth = 8f,
            shadowOffset = 14f
        )

        val avatarRect = RectF(heroRect.left + 38f, heroRect.top + 48f, heroRect.left + 228f, heroRect.top + 238f)
        drawPlayerAvatar(
            canvas = canvas,
            bitmap = avatarBitmap,
            initials = initialsOf(data.playerName),
            rect = avatarRect,
            accentColor = palette.secondaryFill,
            borderColor = palette.border,
            shadowColor = palette.shadow,
            typeface = fonts.display
        )

        val textLeft = avatarRect.right + 36f
        val maxTextW = heroRect.right - textLeft - 36f
        drawFittedText(
            canvas = canvas,
            text = data.playerName.uppercase(),
            x = textLeft,
            y = heroRect.top + 114f,
            maxWidth = maxTextW,
            startSize = 72f,
            minSize = 42f,
            color = palette.heroText,
            typeface = fonts.display
        )

        val modePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.heroText
            typeface = fonts.sans
            isFakeBoldText = true
            textSize = 30f
            alpha = 215
        }
        canvas.drawText(
            "${data.modeLabel.uppercase()} · MVP: ${data.mvpAwardTitle.uppercase()}",
            textLeft,
            heroRect.top + 168f,
            modePaint
        )

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.heroText
            typeface = fonts.mono
            textSize = 27f
            alpha = 200
        }
        canvas.drawText(
            data.mvpAwardSubtitle.uppercase().take(34),
            textLeft,
            heroRect.top + 222f,
            subPaint
        )

        // 3 Chunky Neo-Brutalist Stat Tiles (Captures, Sixes, Pawns Home)
        drawThreeStatTiles(
            canvas = canvas,
            top = 964f,
            bottom = 1316f,
            palette = palette,
            fonts = fonts,
            tiles = listOf(
                StatTile("CAPTURES", data.captures.toString(), palette.secondaryFill, palette.secondaryText),
                StatTile("SIXES", data.sixesRolled.toString(), palette.stickerFill, palette.stickerText),
                StatTile("HOME", "${data.pawnsHome}/${data.tokensToWin}", palette.cardSurface, palette.ink)
            )
        )

        // Graphic Neo-Brutalist Hazard Accent Bar
        drawHazardAccentStrip(canvas, RectF(MARGIN_X, 1378f, WIDTH - MARGIN_X, 1458f), palette, "LUDO TABLE SUMMARY")

        // Head-to-Head Rivalry / Matchup Banner
        val bannerText = data.rivalryLine?.uppercase()
            ?: "${data.playerName.uppercase().take(11)} OWNED ${data.opponentSummary.uppercase().take(12)}"
        drawMatchupBanner(
            canvas = canvas,
            text = bannerText,
            top = 1528f,
            bottom = 1664f,
            palette = palette,
            fonts = fonts
        )
    }

    // -------------------------------------------------------------------------
    // 3. SNAKES & LADDERS / DOTS & BOXES POSTER BODY
    // -------------------------------------------------------------------------
    private fun drawTabletopBody(
        canvas: Canvas,
        data: FlexCardData.TabletopMatchFlex,
        palette: FlexCardPalette,
        fonts: FontSet,
        avatarBitmap: Bitmap?
    ) {
        val heroRect = RectF(MARGIN_X, 612f, WIDTH - MARGIN_X, 902f)
        drawBrutalistBox(
            canvas = canvas,
            rect = heroRect,
            fillColor = palette.heroFill,
            borderColor = palette.border,
            shadowColor = palette.shadow,
            cornerRadius = 28f,
            strokeWidth = 8f,
            shadowOffset = 14f
        )

        val avatarRect = RectF(heroRect.left + 38f, heroRect.top + 48f, heroRect.left + 228f, heroRect.top + 238f)
        drawPlayerAvatar(
            canvas = canvas,
            bitmap = avatarBitmap,
            initials = initialsOf(data.winnerName),
            rect = avatarRect,
            accentColor = palette.secondaryFill,
            borderColor = palette.border,
            shadowColor = palette.shadow,
            typeface = fonts.display
        )

        val textLeft = avatarRect.right + 36f
        val maxTextW = heroRect.right - textLeft - 36f
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.heroText
            typeface = fonts.mono
            textSize = 28f
            alpha = 200
        }
        canvas.drawText("TABLE WINNER", textLeft, heroRect.top + 90f, labelPaint)

        drawFittedText(
            canvas = canvas,
            text = data.winnerName.uppercase(),
            x = textLeft,
            y = heroRect.top + 174f,
            maxWidth = maxTextW,
            startSize = 78f,
            minSize = 44f,
            color = palette.heroText,
            typeface = fonts.display
        )

        canvas.drawText(
            "OPPONENT: ${data.opponentName.uppercase().take(20)}",
            textLeft,
            heroRect.top + 226f,
            labelPaint
        )

        drawThreeStatTiles(
            canvas = canvas,
            top = 964f,
            bottom = 1316f,
            palette = palette,
            fonts = fonts,
            tiles = listOf(
                StatTile(data.stat1Label, data.stat1Value, palette.secondaryFill, palette.secondaryText),
                StatTile(data.stat2Label, data.stat2Value, palette.stickerFill, palette.stickerText),
                StatTile(data.stat3Label, data.stat3Value, palette.cardSurface, palette.ink)
            )
        )

        drawHazardAccentStrip(canvas, RectF(MARGIN_X, 1378f, WIDTH - MARGIN_X, 1458f), palette, data.topPillTag)

        drawMatchupBanner(
            canvas = canvas,
            text = data.matchupBanner,
            top = 1528f,
            bottom = 1664f,
            palette = palette,
            fonts = fonts
        )
    }

    // -------------------------------------------------------------------------
    // 4. PROFILE CAREER STATS POSTER BODY
    // -------------------------------------------------------------------------
    private fun drawCareerProfileBody(
        canvas: Canvas,
        data: FlexCardData.CareerProfileFlex,
        palette: FlexCardPalette,
        fonts: FontSet,
        avatarBitmap: Bitmap?,
        showUsername: Boolean
    ) {
        // Player Identity Hero Card
        val heroRect = RectF(MARGIN_X, 606f, WIDTH - MARGIN_X, 902f)
        drawBrutalistBox(
            canvas = canvas,
            rect = heroRect,
            fillColor = palette.heroFill,
            borderColor = palette.border,
            shadowColor = palette.shadow,
            cornerRadius = 28f,
            strokeWidth = 8f,
            shadowOffset = 14f
        )

        val avatarRect = RectF(heroRect.left + 38f, heroRect.top + 46f, heroRect.left + 236f, heroRect.top + 244f)
        drawPlayerAvatar(
            canvas = canvas,
            bitmap = avatarBitmap,
            initials = initialsOf(data.playerName),
            rect = avatarRect,
            accentColor = palette.secondaryFill,
            borderColor = palette.border,
            shadowColor = palette.shadow,
            typeface = fonts.display
        )

        val textLeft = avatarRect.right + 36f
        val maxTextW = heroRect.right - textLeft - 36f
        drawFittedText(
            canvas = canvas,
            text = data.playerName.uppercase(),
            x = textLeft,
            y = heroRect.top + 114f,
            maxWidth = maxTextW,
            startSize = 72f,
            minSize = 40f,
            color = palette.heroText,
            typeface = fonts.display
        )

        val subLine = if (showUsername && data.playerHandle.isNotBlank()) {
            "${data.playerHandle.uppercase()}  ·  ${data.rankTitle.uppercase()}"
        } else {
            data.rankTitle.uppercase()
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.heroText
            typeface = fonts.mono
            textSize = 29f
        }
        canvas.drawText(subLine.take(32), textLeft, heroRect.top + 168f, subPaint)

        // Secondary rank tag pill inside hero
        drawBrutalistPill(
            canvas = canvas,
            centerX = textLeft + 170f,
            centerY = heroRect.top + 226f,
            text = "${data.friendsCount} FRIENDS · ${data.ludoMatches} MATCHES",
            textSize = 24f,
            typeface = fonts.sans,
            fillColor = palette.secondaryFill,
            textColor = palette.secondaryText,
            borderColor = palette.border,
            shadowColor = palette.shadow,
            padH = 22f,
            padV = 12f,
            strokeWidth = 5f,
            shadowOffset = 6f,
            maxWidth = 370f
        )

        // 2x2 Chunky Neo-Brutalist Career Stat Grid
        val gap = 26f
        val cellW = (CARD_WIDTH - gap) / 2f
        val cellH = 236f
        val gridTop = 958f
        val cells = listOf(
            StatTile("LUDO WINS", data.ludoWins.toString(), palette.cardSurface, palette.ink),
            StatTile("WIN RATE", "${data.ludoWinRate}%", palette.stickerFill, palette.stickerText),
            StatTile("BEST STREAK", "${data.bestStreak}W", palette.secondaryFill, palette.secondaryText),
            StatTile("TOTAL CUTS", data.totalCuts.toString(), palette.cardSurface, palette.ink)
        )
        cells.forEachIndexed { idx, cell ->
            val col = idx % 2
            val row = idx / 2
            val left = MARGIN_X + col * (cellW + gap)
            val top = gridTop + row * (cellH + gap)
            val rect = RectF(left, top, left + cellW, top + cellH)
            drawBrutalistBox(
                canvas = canvas,
                rect = rect,
                fillColor = cell.bg,
                borderColor = palette.border,
                shadowColor = palette.shadow,
                cornerRadius = 24f,
                strokeWidth = 8f,
                shadowOffset = 12f
            )
            drawCenteredText(
                canvas = canvas,
                text = cell.value,
                cx = rect.centerX(),
                cy = rect.top + 114f,
                textSize = 104f,
                color = cell.fg,
                typeface = fonts.display
            )
            drawCenteredText(
                canvas = canvas,
                text = cell.label,
                cx = rect.centerX(),
                cy = rect.bottom - 48f,
                textSize = 30f,
                color = cell.fg,
                typeface = fonts.sans
            )
        }

        // Bottom Status / Challenge Banner
        val bannerLine = data.statusLine.uppercase().take(30)
        drawMatchupBanner(
            canvas = canvas,
            text = bannerLine.ifBlank { "ADD ME ON MORGAN" },
            top = 1528f,
            bottom = 1664f,
            palette = palette,
            fonts = fonts
        )
    }

    // -------------------------------------------------------------------------
    // SHARED NEO-BRUTALIST DRAWING PRIMITIVES
    // -------------------------------------------------------------------------
    private data class StatTile(
        val label: String,
        val value: String,
        @ColorInt val bg: Int,
        @ColorInt val fg: Int
    )

    private fun drawThreeStatTiles(
        canvas: Canvas,
        top: Float,
        bottom: Float,
        palette: FlexCardPalette,
        fonts: FontSet,
        tiles: List<StatTile>
    ) {
        val gap = 24f
        val tileW = (CARD_WIDTH - gap * 2f) / 3f
        tiles.forEachIndexed { idx, tile ->
            val left = MARGIN_X + idx * (tileW + gap)
            val rect = RectF(left, top, left + tileW, bottom)
            drawBrutalistBox(
                canvas = canvas,
                rect = rect,
                fillColor = tile.bg,
                borderColor = palette.border,
                shadowColor = palette.shadow,
                cornerRadius = 26f,
                strokeWidth = 8f,
                shadowOffset = 12f
            )
            val valSize = if (tile.value.length <= 3) 114f else 84f
            drawCenteredText(
                canvas = canvas,
                text = tile.value,
                cx = rect.centerX(),
                cy = rect.top + (rect.height() * 0.45f),
                textSize = valSize,
                color = tile.fg,
                typeface = fonts.display
            )
            drawCenteredText(
                canvas = canvas,
                text = tile.label,
                cx = rect.centerX(),
                cy = rect.bottom - 62f,
                textSize = 29f,
                color = tile.fg,
                typeface = fonts.sans
            )
        }
    }

    private fun drawHazardAccentStrip(
        canvas: Canvas,
        rect: RectF,
        palette: FlexCardPalette,
        label: String
    ) {
        drawBrutalistBox(
            canvas = canvas,
            rect = rect,
            fillColor = palette.cardSurface,
            borderColor = palette.border,
            shadowColor = palette.shadow,
            cornerRadius = 14f,
            strokeWidth = 7f,
            shadowOffset = 9f
        )
        canvas.save()
        val clipPath = Path().apply { addRoundRect(rect, 14f, 14f, Path.Direction.CW) }
        canvas.clipPath(clipPath)
        val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.border
            alpha = 36
            style = Paint.Style.FILL
        }
        var x = rect.left - rect.height()
        while (x < rect.right + rect.height()) {
            val p = Path().apply {
                moveTo(x, rect.bottom)
                lineTo(x + 26f, rect.bottom)
                lineTo(x + 26f + rect.height() * 0.65f, rect.top)
                lineTo(x + rect.height() * 0.65f, rect.top)
                close()
            }
            canvas.drawPath(p, stripePaint)
            x += 58f
        }
        canvas.restore()

        val labelBgW = min(rect.width() - 80f, max(360f, label.length * 24f + 72f))
        val pillRect = RectF(
            rect.centerX() - labelBgW / 2f,
            rect.top + 12f,
            rect.centerX() + labelBgW / 2f,
            rect.bottom - 12f
        )
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.cardSurface
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(pillRect, 8f, 8f, fillPaint)
        drawCenteredText(
            canvas = canvas,
            text = "★  $label  ★",
            cx = rect.centerX(),
            cy = rect.centerY(),
            textSize = 30f,
            color = palette.ink,
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        )
    }

    private fun drawMatchupBanner(
        canvas: Canvas,
        text: String,
        top: Float,
        bottom: Float,
        palette: FlexCardPalette,
        fonts: FontSet
    ) {
        val bannerRect = RectF(MARGIN_X + 74f, top, WIDTH - MARGIN_X - 74f, bottom)
        drawBrutalistBox(
            canvas = canvas,
            rect = bannerRect,
            fillColor = palette.bannerFill,
            borderColor = palette.border,
            shadowColor = palette.shadow,
            cornerRadius = 0f,
            strokeWidth = 8f,
            shadowOffset = 14f
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.bannerText
            typeface = fonts.display
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.01f
        }
        val maxW = bannerRect.width() - 56f
        var size = 64f
        paint.textSize = size
        while (paint.measureText(text) > maxW && size > 32f) {
            size -= 2f
            paint.textSize = size
        }
        val bounds = Rect()
        paint.getTextBounds(text, 0, text.length, bounds)
        val y = bannerRect.centerY() - bounds.exactCenterY()
        canvas.drawText(text, bannerRect.centerX(), y, paint)
    }

    private fun drawBackgroundPattern(
        canvas: Canvas,
        width: Float,
        height: Float,
        palette: FlexCardPalette
    ) {
        // 1. Solid Neo-Brutalist paper/poster backdrop
        canvas.drawColor(palette.canvasBg)

        // 2. Crisp 45px architectural graph-paper grid
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.gridLine
            strokeWidth = 2f
            style = Paint.Style.STROKE
        }
        val step = 45f
        var x = step
        while (x < width) {
            canvas.drawLine(x, 0f, x, FOOTER_TOP, gridPaint)
            x += step
        }
        var y = step
        while (y < FOOTER_TOP) {
            canvas.drawLine(0f, y, width, y, gridPaint)
            y += step
        }

        // 3. Dashed editorial crop brackets (4 corners) + side ticks (matches sample)
        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.border
            strokeWidth = 4.5f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(18f, 14f), 0f)
        }
        // Top-left & top-right L-brackets
        canvas.drawLine(108f, 0f, 108f, 144f, dashPaint)
        canvas.drawLine(0f, 144f, 108f, 144f, dashPaint)
        canvas.drawLine(width - 108f, 0f, width - 108f, 144f, dashPaint)
        canvas.drawLine(width - 108f, 144f, width, 144f, dashPaint)

        // Bottom-left & bottom-right L-brackets above footer
        canvas.drawLine(108f, FOOTER_TOP - 102f, 108f, FOOTER_TOP, dashPaint)
        canvas.drawLine(0f, FOOTER_TOP - 102f, 108f, FOOTER_TOP - 102f, dashPaint)
        canvas.drawLine(width - 108f, FOOTER_TOP - 102f, width - 108f, FOOTER_TOP, dashPaint)
        canvas.drawLine(width - 108f, FOOTER_TOP - 102f, width, FOOTER_TOP - 102f, dashPaint)

        // Slim vertical side dashes
        canvas.drawLine(52f, 836f, 52f, 1110f, dashPaint)
        canvas.drawLine(width - 52f, 836f, width - 52f, 1110f, dashPaint)

        // 4. Crisp 4-point sparkle stars & solid accent dots
        val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.border
            style = Paint.Style.FILL
        }
        drawFourPointStar(canvas, 204f, 274f, 29f, inkPaint)
        drawFourPointStar(canvas, 1022f, 578f, 22f, inkPaint)
        drawFourPointStar(canvas, 1024f, 1368f, 22f, inkPaint)
        drawFourPointStar(canvas, 944f, 1612f, 30f, inkPaint)

        canvas.drawCircle(888f, 210f, 7f, inkPaint)
        canvas.drawCircle(58f, 514f, 7f, inkPaint)
        canvas.drawCircle(140f, 1590f, 7.5f, inkPaint)
    }

    private fun drawFourPointStar(canvas: Canvas, cx: Float, cy: Float, r: Float, paint: Paint) {
        val inner = r * 0.28f
        val p = Path().apply {
            moveTo(cx, cy - r)
            quadTo(cx, cy - inner, cx + r, cy)
            quadTo(cx + inner, cy, cx, cy + r)
            quadTo(cx, cy + inner, cx - r, cy)
            quadTo(cx - inner, cy, cx, cy - r)
            close()
        }
        canvas.drawPath(p, paint)
    }

    private fun drawBrutalistBox(
        canvas: Canvas,
        rect: RectF,
        @ColorInt fillColor: Int,
        @ColorInt borderColor: Int,
        @ColorInt shadowColor: Int,
        cornerRadius: Float,
        strokeWidth: Float = 8f,
        shadowOffset: Float = 12f
    ) {
        val shadowRect = RectF(
            rect.left + shadowOffset,
            rect.top + shadowOffset,
            rect.right + shadowOffset,
            rect.bottom + shadowOffset
        )
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = shadowColor
            style = Paint.Style.FILL
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillColor
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderColor
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
            strokeJoin = Paint.Join.MITER
        }

        if (cornerRadius > 0.5f) {
            canvas.drawRoundRect(shadowRect, cornerRadius, cornerRadius, shadowPaint)
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, fillPaint)
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, borderPaint)
        } else {
            canvas.drawRect(shadowRect, shadowPaint)
            canvas.drawRect(rect, fillPaint)
            canvas.drawRect(rect, borderPaint)
        }
    }

    private fun drawBrutalistPill(
        canvas: Canvas,
        centerX: Float,
        centerY: Float,
        text: String,
        textSize: Float,
        typeface: Typeface,
        @ColorInt fillColor: Int,
        @ColorInt textColor: Int,
        @ColorInt borderColor: Int,
        @ColorInt shadowColor: Int,
        padH: Float = 40f,
        padV: Float = 20f,
        strokeWidth: Float = 7f,
        shadowOffset: Float = 9f,
        maxWidth: Float = 860f
    ) {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            this.typeface = typeface
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.02f
        }
        var size = textSize
        textPaint.textSize = size
        while (textPaint.measureText(text) + padH * 2f > maxWidth && size > 20f) {
            size -= 1.5f
            textPaint.textSize = size
        }

        val textW = textPaint.measureText(text)
        val bounds = Rect()
        textPaint.getTextBounds(text, 0, text.length, bounds)
        val pillW = min(maxWidth, textW + padH * 2f)
        val pillH = bounds.height() + padV * 2f

        val rect = RectF(
            centerX - pillW / 2f,
            centerY - pillH / 2f,
            centerX + pillW / 2f,
            centerY + pillH / 2f
        )
        drawBrutalistBox(
            canvas = canvas,
            rect = rect,
            fillColor = fillColor,
            borderColor = borderColor,
            shadowColor = shadowColor,
            cornerRadius = pillH / 2f,
            strokeWidth = strokeWidth,
            shadowOffset = shadowOffset
        )
        canvas.drawText(text, rect.centerX(), rect.centerY() - bounds.exactCenterY(), textPaint)
    }

    private fun drawTiltedSticker(
        canvas: Canvas,
        text: String,
        centerX: Float,
        centerY: Float,
        rotationDeg: Float,
        @ColorInt fillColor: Int,
        @ColorInt textColor: Int,
        @ColorInt borderColor: Int,
        @ColorInt shadowColor: Int,
        typeface: Typeface
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            this.typeface = typeface
            isFakeBoldText = true
            textSize = 54f
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.01f
        }
        while (paint.measureText(text) > 310f && paint.textSize > 32f) {
            paint.textSize -= 2f
        }
        val bounds = Rect()
        paint.getTextBounds(text, 0, text.length, bounds)
        val w = paint.measureText(text) + 64f
        val h = bounds.height() + 48f
        val rect = RectF(-w / 2f, -h / 2f, w / 2f, h / 2f)

        canvas.save()
        canvas.translate(centerX, centerY)
        canvas.rotate(rotationDeg)
        drawBrutalistBox(
            canvas = canvas,
            rect = rect,
            fillColor = fillColor,
            borderColor = borderColor,
            shadowColor = shadowColor,
            cornerRadius = 16f,
            strokeWidth = 7.5f,
            shadowOffset = 10f
        )
        canvas.drawText(text, 0f, -bounds.exactCenterY(), paint)
        canvas.restore()
    }

    private fun drawGiantHeadline(
        canvas: Canvas,
        text: String,
        yBaseline: Float,
        palette: FlexCardPalette,
        typeface: Typeface
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.ink
            this.typeface = typeface
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
            letterSpacing = -0.025f
        }
        val maxW = WIDTH - MARGIN_X * 1.9f
        var size = 186f
        paint.textSize = size
        while (paint.measureText(text) > maxW && size > 92f) {
            size -= 4f
            paint.textSize = size
        }
        canvas.drawText(text, WIDTH / 2f, yBaseline, paint)
    }

    private fun drawChessEvalGraph(
        canvas: Canvas,
        cardRect: RectF,
        evalHistory: List<Float>,
        palette: FlexCardPalette
    ) {
        val padL = 44f
        val padR = 44f
        val padT = 42f
        val padB = 42f
        val plot = RectF(
            cardRect.left + padL,
            cardRect.top + padT,
            cardRect.right - padR,
            cardRect.bottom - padB
        )
        val midY = plot.centerY()

        val points = if (evalHistory.size >= 2) evalHistory else listOf(0f, 0.5f, -0.4f, 1.2f, 4.0f)
        val maxAbs = max(5.5f, points.maxOf { abs(it) }.coerceAtMost(8f))
        val xs = FloatArray(points.size)
        val ys = FloatArray(points.size)
        val denom = (points.size - 1).coerceAtLeast(1).toFloat()
        for (i in points.indices) {
            xs[i] = plot.left + (i / denom) * plot.width()
            val norm = (points[i] / maxAbs).coerceIn(-0.92f, 0.92f)
            ys[i] = midY - norm * (plot.height() * 0.48f)
        }

        val curvePath = Path().apply {
            moveTo(xs[0], ys[0])
            for (i in 0 until points.size - 1) {
                val cx = (xs[i] + xs[i + 1]) / 2f
                cubicTo(cx, ys[i], cx, ys[i + 1], xs[i + 1], ys[i + 1])
            }
        }
        val areaPath = Path(curvePath).apply {
            lineTo(xs.last(), midY)
            lineTo(xs.first(), midY)
            close()
        }

        // Fill above zero baseline (positive advantage)
        canvas.save()
        canvas.clipRect(plot.left, plot.top, plot.right, midY)
        canvas.drawPath(
            areaPath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.evalPositiveFill
                style = Paint.Style.FILL
            }
        )
        canvas.restore()

        // Fill below zero baseline (opponent pressure / comeback trough)
        canvas.save()
        canvas.clipRect(plot.left, midY, plot.right, plot.bottom)
        canvas.drawPath(
            areaPath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.evalNegativeFill
                style = Paint.Style.FILL
            }
        )
        canvas.restore()

        // Horizontal zero line & crisp L-axis
        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.border
            strokeWidth = 5f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.SQUARE
        }
        canvas.drawLine(plot.left, midY, plot.right, midY, axisPaint)
        canvas.drawLine(plot.left, plot.top, plot.left, plot.bottom, axisPaint)
        canvas.drawLine(plot.left, plot.bottom, plot.right, plot.bottom, axisPaint)

        // Bold curve outline
        val curvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.border
            strokeWidth = 7.5f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(curvePath, curvePaint)
    }

    private fun drawPlayerAvatar(
        canvas: Canvas,
        bitmap: Bitmap?,
        initials: String,
        rect: RectF,
        @ColorInt accentColor: Int,
        @ColorInt borderColor: Int,
        @ColorInt shadowColor: Int,
        typeface: Typeface
    ) {
        drawBrutalistBox(
            canvas = canvas,
            rect = rect,
            fillColor = accentColor,
            borderColor = borderColor,
            shadowColor = shadowColor,
            cornerRadius = 24f,
            strokeWidth = 7f,
            shadowOffset = 9f
        )
        if (bitmap != null && !bitmap.isRecycled) {
            canvas.save()
            val inset = 4f
            val clipRect = RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
            val clip = Path().apply { addRoundRect(clipRect, 20f, 20f, Path.Direction.CW) }
            canvas.clipPath(clip)

            // Center-crop bitmap inside square
            val srcSize = min(bitmap.width, bitmap.height)
            val srcLeft = (bitmap.width - srcSize) / 2
            val srcTop = (bitmap.height - srcSize) / 2
            val srcRect = Rect(srcLeft, srcTop, srcLeft + srcSize, srcTop + srcSize)
            canvas.drawBitmap(bitmap, srcRect, clipRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
        } else {
            drawCenteredText(
                canvas = canvas,
                text = initials,
                cx = rect.centerX(),
                cy = rect.centerY(),
                textSize = 78f,
                color = Color.WHITE,
                typeface = typeface
            )
        }
    }

    private fun drawZineFooter(
        canvas: Canvas,
        palette: FlexCardPalette,
        fonts: FontSet,
        handle: String,
        showUsername: Boolean
    ) {
        val footerRect = RectF(0f, FOOTER_TOP, WIDTH.toFloat(), HEIGHT.toFloat())
        canvas.drawRect(
            footerRect,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.footerBg
                style = Paint.Style.FILL
            }
        )
        canvas.drawLine(
            0f,
            FOOTER_TOP,
            WIDTH.toFloat(),
            FOOTER_TOP,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.border
                strokeWidth = 7.5f
            }
        )

        val midY = (FOOTER_TOP + HEIGHT) / 2f
        val wordPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.footerText
            typeface = fonts.display
            isFakeBoldText = true
            textSize = 68f
            letterSpacing = -0.02f
        }
        val wBounds = Rect()
        wordPaint.getTextBounds("MORGAN", 0, 6, wBounds)
        canvas.drawText("MORGAN", 52f, midY - wBounds.exactCenterY(), wordPaint)

        // Crisp 4-color 2x2 Morgan emblem
        val tileStart = 296f
        val tileSize = 20f
        val tileTop = midY - tileSize
        val emblemColors = intArrayOf(
            0xFFF59E0B.toInt(), // Amber
            0xFF3B82F6.toInt(), // Blue
            0xFF22C55E.toInt(), // Emerald
            0xFFEF4444.toInt()  // Signal Red
        )
        val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        tilePaint.color = emblemColors[0]
        canvas.drawRect(tileStart, tileTop, tileStart + tileSize, tileTop + tileSize, tilePaint)
        tilePaint.color = emblemColors[1]
        canvas.drawRect(tileStart + tileSize, tileTop, tileStart + tileSize * 2f, tileTop + tileSize, tilePaint)
        tilePaint.color = emblemColors[2]
        canvas.drawRect(tileStart, tileTop + tileSize, tileStart + tileSize, tileTop + tileSize * 2f, tilePaint)
        tilePaint.color = emblemColors[3]
        canvas.drawRect(tileStart + tileSize, tileTop + tileSize, tileStart + tileSize * 2f, tileTop + tileSize * 2f, tilePaint)

        val tagline = if (showUsername && handle.isNotBlank()) {
            "${handle.uppercase()}  ·  CHESS · LUDO · ZERO ADS"
        } else {
            "CHESS · LUDO · LIVE VOICE · ZERO ADS"
        }
        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.footerText
            typeface = fonts.sans
            isFakeBoldText = true
            textSize = 28f
            letterSpacing = 0.02f
        }
        val maxTagW = WIDTH - (tileStart + tileSize * 2f + 28f) - 42f
        while (tagPaint.measureText(tagline) > maxTagW && tagPaint.textSize > 19f) {
            tagPaint.textSize -= 1f
        }
        val tBounds = Rect()
        tagPaint.getTextBounds(tagline, 0, tagline.length, tBounds)
        canvas.drawText(tagline, tileStart + tileSize * 2f + 26f, midY - tBounds.exactCenterY(), tagPaint)
    }

    private fun drawCenteredText(
        canvas: Canvas,
        text: String,
        cx: Float,
        cy: Float,
        textSize: Float,
        @ColorInt color: Int,
        typeface: Typeface
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.typeface = typeface
            isFakeBoldText = true
            this.textSize = textSize
            textAlign = Paint.Align.CENTER
        }
        val bounds = Rect()
        paint.getTextBounds(text, 0, text.length, bounds)
        canvas.drawText(text, cx, cy - bounds.exactCenterY(), paint)
    }

    private fun drawFittedText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        maxWidth: Float,
        startSize: Float,
        minSize: Float,
        @ColorInt color: Int,
        typeface: Typeface
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.typeface = typeface
            isFakeBoldText = true
            textSize = startSize
            letterSpacing = -0.02f
        }
        var size = startSize
        while (paint.measureText(text) > maxWidth && size > minSize) {
            size -= 2f
            paint.textSize = size
        }
        canvas.drawText(text, x, y, paint)
    }

    private fun initialsOf(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
            parts.isNotEmpty() -> parts[0].take(2).uppercase()
            else -> "M"
        }
    }
}
