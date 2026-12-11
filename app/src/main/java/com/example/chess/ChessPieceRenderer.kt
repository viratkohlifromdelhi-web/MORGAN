package com.example.chess

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.util.concurrent.ConcurrentHashMap

/**
 * Supersampled `192 x 192` Staunton vector piece sprite renderer & in-memory cache.
 *
 * Strictly bans Unicode chess text glyphs (`♔♕♖♗♘♙`) — every piece is drawn with tournament-
 * proportioned cubic Bézier silhouettes:
 * - **White (Warm Sculpted Ivory):** Ivory linear gradient (`#FFFDF9 -> #EDE3D2 -> #D4C6B0`),
 *   crisp espresso contour (`#2B231E`, `4.5f` px), delicate inner collar/crown lines, and pedestal shadow.
 * - **Black (Sculpted Ebony & Champagne Trim):** Obsidian-walnut radial sheen (`#453E39 -> #211D1B -> #110E0D`),
 *   dark outer contour (`#0A0807`), and warm champagne-ivory inner detail lines (`#E8DEC8`, `3.2f` px)
 *   so every Black piece stays razor-sharp even on dark board squares.
 */
object ChessPieceSpriteCache {
    private const val SPRITE_SIZE = 192
    private val cache = ConcurrentHashMap<ChessPieceInfo, ImageBitmap>()

    fun getSprite(piece: ChessPieceInfo): ImageBitmap {
        return cache.getOrPut(piece) { renderPieceSprite(piece) }
    }

    fun getSprite(type: ChessPieceType, side: ChessSide): ImageBitmap =
        getSprite(ChessPieceInfo(type = type, side = side))

    private fun renderPieceSprite(piece: ChessPieceInfo): ImageBitmap {
        val bmp = Bitmap.createBitmap(SPRITE_SIZE, SPRITE_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bmp)
        val isWhite = piece.side == ChessSide.WHITE

        // Soft ground shadow under pedestal
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x42000000
            style = Paint.Style.FILL
        }
        canvas.drawOval(38f, 164f, 154f, 181f, shadowPaint)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = if (isWhite) {
                LinearGradient(
                    42f, 24f, 152f, 174f,
                    intArrayOf(0xFFFFFDF9.toInt(), 0xFFEDE3D2.toInt(), 0xFFD4C6B0.toInt()),
                    floatArrayOf(0f, 0.58f, 1f),
                    Shader.TileMode.CLAMP
                )
            } else {
                RadialGradient(
                    72f, 56f, 128f,
                    intArrayOf(0xFF4A423D.toInt(), 0xFF211D1B.toInt(), 0xFF110E0D.toInt()),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
        }

        val outerStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = if (isWhite) 4.6f else 4.2f
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            color = if (isWhite) 0xFF2B231E.toInt() else 0xFF0A0807.toInt()
        }

        // Subtle luminous rim on Black silhouette so edges pop on dark squares too
        val rimStrokePaint = if (!isWhite) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.6f
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
                color = 0x55E8DEC8
            }
        } else null

        val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = if (isWhite) 3.1f else 3.2f
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            color = if (isWhite) 0xFF473A32.toInt() else 0xFFE8DEC8.toInt()
        }

        val detailFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = if (isWhite) 0xFF2B231E.toInt() else 0xFFE8DEC8.toInt()
        }

        when (piece.type) {
            ChessPieceType.KING -> drawKing(canvas, fillPaint, outerStrokePaint, rimStrokePaint, detailPaint)
            ChessPieceType.QUEEN -> drawQueen(canvas, fillPaint, outerStrokePaint, rimStrokePaint, detailPaint)
            ChessPieceType.ROOK -> drawRook(canvas, fillPaint, outerStrokePaint, rimStrokePaint, detailPaint)
            ChessPieceType.BISHOP -> drawBishop(canvas, fillPaint, outerStrokePaint, rimStrokePaint, detailPaint)
            ChessPieceType.KNIGHT -> drawKnight(canvas, fillPaint, outerStrokePaint, rimStrokePaint, detailPaint, detailFillPaint)
            ChessPieceType.PAWN -> drawPawn(canvas, fillPaint, outerStrokePaint, rimStrokePaint, detailPaint)
        }

        return bmp.asImageBitmap()
    }

    private fun drawPedestalBase(
        canvas: AndroidCanvas,
        fillPaint: Paint,
        outerStroke: Paint,
        rimStroke: Paint?,
        detailPaint: Paint,
        leftX: Float = 44f,
        rightX: Float = 148f
    ) {
        val basePath = Path().apply {
            moveTo(leftX + 10f, 134f)
            cubicTo(leftX + 4f, 140f, leftX + 2f, 147f, leftX + 6f, 152f)
            lineTo(leftX, 165f)
            cubicTo(leftX, 171f, leftX + 8f, 173f, 96f, 173f)
            cubicTo(rightX - 8f, 173f, rightX, 171f, rightX, 165f)
            lineTo(rightX - 6f, 152f)
            cubicTo(rightX - 2f, 147f, rightX - 4f, 140f, rightX - 10f, 134f)
            close()
        }
        canvas.drawPath(basePath, fillPaint)
        canvas.drawPath(basePath, outerStroke)
        rimStroke?.let { canvas.drawPath(basePath, it) }

        // Tiered collar lines
        canvas.drawLine(leftX + 10f, 147f, rightX - 10f, 147f, detailPaint)
        canvas.drawLine(leftX + 7f, 161f, rightX - 7f, 161f, detailPaint)
    }

    private fun drawKing(
        canvas: AndroidCanvas,
        fillPaint: Paint,
        outerStroke: Paint,
        rimStroke: Paint?,
        detailPaint: Paint
    ) {
        // Maltese cross finial
        val cross = Path().apply {
            moveTo(91f, 15f)
            lineTo(101f, 15f)
            lineTo(100f, 27f)
            lineTo(112f, 26f)
            lineTo(112f, 36f)
            lineTo(100f, 35f)
            lineTo(101f, 48f)
            lineTo(91f, 48f)
            lineTo(92f, 35f)
            lineTo(80f, 36f)
            lineTo(80f, 26f)
            lineTo(92f, 27f)
            close()
        }
        canvas.drawPath(cross, fillPaint)
        canvas.drawPath(cross, outerStroke)
        rimStroke?.let { canvas.drawPath(cross, it) }

        // Sculpted flared crown + torso
        val body = Path().apply {
            moveTo(96f, 49f)
            cubicTo(114f, 48f, 138f, 52f, 142f, 70f)
            cubicTo(145f, 84f, 133f, 99f, 126f, 114f)
            cubicTo(123f, 121f, 128f, 129f, 134f, 135f)
            lineTo(58f, 135f)
            cubicTo(64f, 129f, 69f, 121f, 66f, 114f)
            cubicTo(59f, 99f, 47f, 84f, 50f, 70f)
            cubicTo(54f, 52f, 78f, 48f, 96f, 49f)
            close()
        }
        canvas.drawPath(body, fillPaint)
        canvas.drawPath(body, outerStroke)
        rimStroke?.let { canvas.drawPath(body, it) }

        // Crown inner curves & collar
        val innerCrown = Path().apply {
            moveTo(96f, 54f)
            lineTo(96f, 110f)
            moveTo(64f, 76f)
            cubicTo(78f, 68f, 114f, 68f, 128f, 76f)
            moveTo(66f, 114f)
            cubicTo(82f, 108f, 110f, 108f, 126f, 114f)
            moveTo(62f, 126f)
            cubicTo(80f, 121f, 112f, 121f, 130f, 126f)
        }
        canvas.drawPath(innerCrown, detailPaint)
        drawPedestalBase(canvas, fillPaint, outerStroke, rimStroke, detailPaint, 43f, 149f)
    }

    private fun drawQueen(
        canvas: AndroidCanvas,
        fillPaint: Paint,
        outerStroke: Paint,
        rimStroke: Paint?,
        detailPaint: Paint
    ) {
        // 5-point coronet + tapered gown
        val body = Path().apply {
            moveTo(41f, 62f)
            lineTo(64f, 98f)
            lineTo(66f, 46f)
            lineTo(84f, 93f)
            lineTo(96f, 38f)
            lineTo(108f, 93f)
            lineTo(126f, 46f)
            lineTo(128f, 98f)
            lineTo(151f, 62f)
            lineTo(136f, 120f)
            cubicTo(134f, 127f, 135f, 131f, 138f, 136f)
            lineTo(54f, 136f)
            cubicTo(57f, 131f, 58f, 127f, 56f, 120f)
            close()
        }
        canvas.drawPath(body, fillPaint)
        canvas.drawPath(body, outerStroke)
        rimStroke?.let { canvas.drawPath(body, it) }

        // 5 crown pearls
        val pearls = listOf(
            39f to 57f,
            66f to 41f,
            96f to 32f,
            126f to 41f,
            153f to 57f
        )
        for ((px, py) in pearls) {
            canvas.drawCircle(px, py, 7.2f, fillPaint)
            canvas.drawCircle(px, py, 7.2f, outerStroke)
            rimStroke?.let { canvas.drawCircle(px, py, 7.2f, it) }
        }

        // Waist & coronet trim arcs
        val trim = Path().apply {
            moveTo(60f, 114f)
            cubicTo(80f, 107f, 112f, 107f, 132f, 114f)
            moveTo(58f, 126f)
            cubicTo(80f, 120f, 112f, 120f, 134f, 126f)
        }
        canvas.drawPath(trim, detailPaint)
        drawPedestalBase(canvas, fillPaint, outerStroke, rimStroke, detailPaint, 43f, 149f)
    }

    private fun drawRook(
        canvas: AndroidCanvas,
        fillPaint: Paint,
        outerStroke: Paint,
        rimStroke: Paint?,
        detailPaint: Paint
    ) {
        // 3-crenellation battlement turret + tapered stone tower
        val turret = Path().apply {
            moveTo(50f, 40f)
            lineTo(68f, 40f)
            lineTo(68f, 56f)
            lineTo(84f, 56f)
            lineTo(84f, 40f)
            lineTo(108f, 40f)
            lineTo(108f, 56f)
            lineTo(124f, 56f)
            lineTo(124f, 40f)
            lineTo(142f, 40f)
            lineTo(142f, 74f)
            lineTo(128f, 84f)
            lineTo(132f, 136f)
            lineTo(60f, 136f)
            lineTo(64f, 84f)
            lineTo(50f, 74f)
            close()
        }
        canvas.drawPath(turret, fillPaint)
        canvas.drawPath(turret, outerStroke)
        rimStroke?.let { canvas.drawPath(turret, it) }

        // Masonry & collar accent lines
        canvas.drawLine(55f, 72f, 137f, 72f, detailPaint)
        canvas.drawLine(66f, 85f, 126f, 85f, detailPaint)
        canvas.drawLine(63f, 124f, 129f, 124f, detailPaint)
        drawPedestalBase(canvas, fillPaint, outerStroke, rimStroke, detailPaint, 46f, 146f)
    }

    private fun drawBishop(
        canvas: AndroidCanvas,
        fillPaint: Paint,
        outerStroke: Paint,
        rimStroke: Paint?,
        detailPaint: Paint
    ) {
        // Pointed Staunton miter + waist
        val miter = Path().apply {
            moveTo(96f, 40f)
            cubicTo(118f, 54f, 131f, 78f, 124f, 102f)
            cubicTo(120f, 113f, 121f, 122f, 128f, 136f)
            lineTo(64f, 136f)
            cubicTo(71f, 122f, 72f, 113f, 68f, 102f)
            cubicTo(61f, 78f, 74f, 54f, 96f, 40f)
            close()
        }
        canvas.drawPath(miter, fillPaint)
        canvas.drawPath(miter, outerStroke)
        rimStroke?.let { canvas.drawPath(miter, it) }

        // Top finial orb
        canvas.drawCircle(96f, 30f, 9f, fillPaint)
        canvas.drawCircle(96f, 30f, 9f, outerStroke)
        rimStroke?.let { canvas.drawCircle(96f, 30f, 9f, it) }

        // Classic diagonal bishop cleft + collar ring
        val detail = Path().apply {
            moveTo(86f, 82f)
            lineTo(113f, 57f)
            moveTo(96f, 74f)
            lineTo(96f, 96f)
            moveTo(85f, 85f)
            lineTo(107f, 85f)
            moveTo(71f, 114f)
            cubicTo(85f, 109f, 107f, 109f, 121f, 114f)
            moveTo(68f, 126f)
            cubicTo(84f, 122f, 108f, 122f, 124f, 126f)
        }
        canvas.drawPath(detail, detailPaint)
        drawPedestalBase(canvas, fillPaint, outerStroke, rimStroke, detailPaint, 46f, 146f)
    }

    private fun drawKnight(
        canvas: AndroidCanvas,
        fillPaint: Paint,
        outerStroke: Paint,
        rimStroke: Paint?,
        detailPaint: Paint,
        detailFill: Paint
    ) {
        // Classic sculpted Staunton horse head profile facing left
        val horse = Path().apply {
            moveTo(58f, 136f)
            cubicTo(61f, 116f, 72f, 103f, 84f, 92f)
            // Under jaw & snout
            cubicTo(72f, 94f, 61f, 98f, 50f, 96f)
            cubicTo(42f, 94f, 40f, 85f, 44f, 78f)
            cubicTo(50f, 68f, 62f, 56f, 72f, 46f)
            // Pointed ear
            lineTo(75f, 27f)
            lineTo(89f, 40f)
            // Arched crest & mane sweeping down to neck
            cubicTo(112f, 40f, 136f, 56f, 142f, 84f)
            cubicTo(146f, 104f, 140f, 122f, 134f, 136f)
            close()
        }
        canvas.drawPath(horse, fillPaint)
        canvas.drawPath(horse, outerStroke)
        rimStroke?.let { canvas.drawPath(horse, it) }

        // Mane sweep, bridle, nostril, and eye
        val mane = Path().apply {
            moveTo(96f, 48f)
            cubicTo(118f, 54f, 130f, 78f, 125f, 126f)
            moveTo(74f, 90f)
            cubicTo(86f, 86f, 95f, 78f, 96f, 68f)
        }
        canvas.drawPath(mane, detailPaint)
        canvas.drawCircle(74f, 63f, 3.8f, detailFill)
        canvas.drawCircle(52f, 84f, 2.5f, detailFill)

        drawPedestalBase(canvas, fillPaint, outerStroke, rimStroke, detailPaint, 45f, 147f)
    }

    private fun drawPawn(
        canvas: AndroidCanvas,
        fillPaint: Paint,
        outerStroke: Paint,
        rimStroke: Paint?,
        detailPaint: Paint
    ) {
        // Flared torso
        val torso = Path().apply {
            moveTo(81f, 82f)
            lineTo(111f, 82f)
            cubicTo(113f, 104f, 122f, 120f, 130f, 136f)
            lineTo(62f, 136f)
            cubicTo(70f, 120f, 79f, 104f, 81f, 82f)
            close()
        }
        canvas.drawPath(torso, fillPaint)
        canvas.drawPath(torso, outerStroke)
        rimStroke?.let { canvas.drawPath(torso, it) }

        // Slim collar ring
        val collar = Path().apply {
            moveTo(71f, 81f)
            cubicTo(71f, 73f, 121f, 73f, 121f, 81f)
            cubicTo(121f, 89f, 71f, 89f, 71f, 81f)
            close()
        }
        canvas.drawPath(collar, fillPaint)
        canvas.drawPath(collar, outerStroke)
        rimStroke?.let { canvas.drawPath(collar, it) }

        // Spherical pawn head
        canvas.drawCircle(96f, 54f, 22f, fillPaint)
        canvas.drawCircle(96f, 54f, 22f, outerStroke)
        rimStroke?.let { canvas.drawCircle(96f, 54f, 22f, it) }

        // Inner collar detail line
        canvas.drawLine(76f, 81f, 116f, 81f, detailPaint)
        drawPedestalBase(canvas, fillPaint, outerStroke, rimStroke, detailPaint, 48f, 144f)
    }
}
