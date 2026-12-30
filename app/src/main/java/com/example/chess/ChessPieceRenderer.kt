package com.example.chess

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.util.concurrent.ConcurrentHashMap

/**
 * High-DPI supersampled **Neo** flat geometric Chess piece sprite renderer & in-memory cache.
 *
 * Matches the classic Tournament Green + Neo visual specification:
 * - **White (`wP..wK`):** Pure `#FFFFFF` fill, subtle flat 2-tone right-edge shading (`#E2E2E2`),
 *   and crisp uniform charcoal outline (`#2E2E2E`, `2.45f` in a `100x100` normalized viewport).
 * - **Black (`bP..bK`):** Matte deep charcoal `#3A3A3A` fill, subtle darker right-side shade (`#262626`),
 *   crisp `#222222` edge, and **true transparent negative-space cutouts** (`PorterDuff.Mode.CLEAR`
 *   plus disjoint body/pedestal paths) so the green/cream board square shows cleanly through the
 *   horizontal base gap, Bishop diagonal slash, Knight eye, and King inner crown cleft.
 * - **Pedestal Base:** Signature detached flat-bottomed, gently domed pedestal (`y = 77.2..90.0`)
 *   separated by a crisp negative-space horizontal gap (`y = 70.0..77.2`) on Rook, Knight, Bishop,
 *   Queen, and King; unified smooth bell silhouette on Pawn.
 * - **Proportion & Baseline:** Normalized in a `100x100` square viewport (`~82–84%` visual height,
 *   bottom baseline consistently aligned at `y = 90.0`, i.e., `0.90 * cellSize`).
 */
object ChessPieceSpriteCache {
    private const val DEFAULT_SPRITE_SIZE = 256

    private data class SizedSpriteKey(val piece: ChessPieceInfo, val sizeBucketPx: Int)

    private val cache = ConcurrentHashMap<SizedSpriteKey, ImageBitmap>()

    private fun quantizeSize(requestedPx: Int): Int = when {
        requestedPx <= 96 -> 128
        requestedPx <= 256 -> 256
        else -> 320
    }

    fun getSprite(piece: ChessPieceInfo, targetSizePx: Int = DEFAULT_SPRITE_SIZE): ImageBitmap {
        val bucket = quantizeSize(targetSizePx)
        return cache.getOrPut(SizedSpriteKey(piece, bucket)) {
            renderNeoPieceSprite(piece, bucket)
        }
    }

    fun getSprite(
        type: ChessPieceType,
        side: ChessSide,
        targetSizePx: Int = DEFAULT_SPRITE_SIZE
    ): ImageBitmap = getSprite(ChessPieceInfo(type = type, side = side), targetSizePx)

    fun clear() {
        cache.clear()
    }

    private fun renderNeoPieceSprite(piece: ChessPieceInfo, sizePx: Int): ImageBitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bmp)
        val scale = sizePx / 100f
        val isWhite = piece.side == ChessSide.WHITE

        // Scale normalized 100x100 coordinate space cleanly to target bitmap pixels
        canvas.save()
        canvas.scale(scale, scale)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = if (isWhite) 0xFFFFFFFF.toInt() else 0xFF3A3A3A.toInt()
        }
        val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = if (isWhite) 0xFFE2E2E2.toInt() else 0xFF262626.toInt()
        }
        val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = if (isWhite) 2.45f else 1.35f
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            color = if (isWhite) 0xFF2E2E2E.toInt() else 0xFF222222.toInt()
        }
        val detailFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = 0xFF2E2E2E.toInt()
        }
        val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        val clearStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }

        val bodyPath = when (piece.type) {
            ChessPieceType.PAWN -> buildPawnBodyPath()
            ChessPieceType.ROOK -> buildRookBodyPath()
            ChessPieceType.KNIGHT -> buildKnightBodyPath()
            ChessPieceType.BISHOP -> buildBishopBodyPath()
            ChessPieceType.QUEEN -> buildQueenBodyPath()
            ChessPieceType.KING -> buildKingBodyPath()
        }
        val basePath = if (piece.type == ChessPieceType.PAWN) null else buildDetachedPedestalPath()

        // 0. Subtle baked contact shadow seats pieces cleanly on Wood, Slate, Marble & Frosted OLED
        val contactShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = if (isWhite) 0x26000000 else 0x33000000
        }
        val shadowHalfW = if (piece.type == ChessPieceType.PAWN) 28.0f else 33.5f
        canvas.drawOval(
            RectF(50f - shadowHalfW, 87.2f, 50f + shadowHalfW, 94.2f),
            contactShadowPaint
        )

        // 1. Render main body with flat 2-tone right-edge shading & clean outline
        drawShadedShape(
            canvas = canvas,
            shape = bodyPath,
            fillPaint = fillPaint,
            shadePaint = shadePaint,
            outlinePaint = outlinePaint,
            shadeShiftX = 5.2f,
            shadeShiftY = 1.3f
        )

        // 2. Render detached Neo pedestal base (true transparent gap at y = 70.0..77.2)
        if (basePath != null) {
            drawShadedShape(
                canvas = canvas,
                shape = basePath,
                fillPaint = fillPaint,
                shadePaint = shadePaint,
                outlinePaint = outlinePaint,
                shadeShiftX = 6.0f,
                shadeShiftY = 1.6f
            )
        }

        // 3. Apply signature Neo piece cutouts & crisp details
        when (piece.type) {
            ChessPieceType.KNIGHT -> {
                if (isWhite) {
                    canvas.drawCircle(38.0f, 32.5f, 3.0f, detailFillPaint)
                } else {
                    // True transparent eye cutout so the green/cream square peeks through
                    canvas.drawCircle(38.0f, 32.5f, 3.1f, clearPaint)
                }
            }

            ChessPieceType.BISHOP -> {
                val slashPath = Path().apply {
                    moveTo(67.5f, 31.8f)
                    lineTo(49.5f, 49.5f)
                }
                if (isWhite) {
                    // Clipped strictly inside bodyPath so the slash joins the right outline with zero overhang
                    val whiteSlashOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 4.5f
                        strokeCap = Paint.Cap.ROUND
                        color = 0xFF2E2E2E.toInt()
                    }
                    canvas.save()
                    canvas.clipPath(bodyPath)
                    canvas.drawPath(slashPath, whiteSlashOutline)
                    canvas.restore()
                } else {
                    // True transparent diagonal mitre slash slicing cleanly from right edge inward
                    clearStrokePaint.strokeWidth = 5.8f
                    canvas.drawPath(slashPath, clearStrokePaint)
                }
            }

            ChessPieceType.KING -> {
                val cleftPath = buildKingCenterCleftPath()
                if (isWhite) {
                    val cleftStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 2.4f
                        strokeJoin = Paint.Join.ROUND
                        strokeCap = Paint.Cap.ROUND
                        color = 0xFF2E2E2E.toInt()
                    }
                    canvas.drawPath(cleftPath, cleftStroke)
                } else {
                    // True transparent inner crown cleft cutout matching the reference Black King
                    canvas.drawPath(cleftPath, clearPaint)
                }
            }

            else -> Unit
        }

        canvas.restore()
        return bmp.asImageBitmap()
    }

    /**
     * Paints a unified flat silhouette with subtle 2-tone right-side shading computed via geometric
     * path difference (`shape - shifted(shape)`), followed by a crisp uniform outer stroke.
     */
    private fun drawShadedShape(
        canvas: AndroidCanvas,
        shape: Path,
        fillPaint: Paint,
        shadePaint: Paint,
        outlinePaint: Paint,
        shadeShiftX: Float,
        shadeShiftY: Float
    ) {
        canvas.drawPath(shape, fillPaint)

        val shifted = Path(shape)
        val matrix = Matrix().apply { setTranslate(-shadeShiftX, -shadeShiftY) }
        shifted.transform(matrix)
        val rightEdgeShade = Path(shape)
        rightEdgeShade.op(shifted, Path.Op.DIFFERENCE)

        canvas.save()
        canvas.clipPath(shape)
        canvas.drawPath(rightEdgeShade, shadePaint)
        canvas.restore()

        canvas.drawPath(shape, outlinePaint)
    }

    /**
     * Signature Neo detached horizontal pedestal base (`y = 77.2..90.0`, width `66`).
     * Flat bottom with crisp rounded top shoulders, cleanly separated from upper body (`y = 70.0`).
     */
    private fun buildDetachedPedestalPath(): Path = Path().apply {
        moveTo(17.0f, 87.6f)
        cubicTo(17.0f, 80.2f, 22.0f, 77.2f, 29.5f, 77.2f)
        lineTo(70.5f, 77.2f)
        cubicTo(78.0f, 77.2f, 83.0f, 80.2f, 83.0f, 87.6f)
        cubicTo(83.0f, 89.2f, 81.8f, 90.0f, 80.0f, 90.0f)
        lineTo(20.0f, 90.0f)
        cubicTo(18.2f, 90.0f, 17.0f, 89.2f, 17.0f, 87.6f)
        close()
    }

    /**
     * 1. Neo Pawn: Unified smooth bell silhouette (NO detached base gap).
     * Compact spherical head `(50, 32.5, r=13.6)`, soft neck collar, smoothly flared bell skirt to `y = 90.0`.
     */
    private fun buildPawnBodyPath(): Path {
        val head = Path().apply {
            addCircle(50.0f, 32.5f, 13.6f, Path.Direction.CW)
        }
        val collar = Path().apply {
            addRoundRect(RectF(36.0f, 44.0f, 64.0f, 51.2f), 3.8f, 3.8f, Path.Direction.CW)
        }
        val skirt = Path().apply {
            moveTo(39.5f, 49.0f)
            lineTo(60.5f, 49.0f)
            cubicTo(61.5f, 62.5f, 69.5f, 72.0f, 76.8f, 82.0f)
            cubicTo(78.1f, 83.9f, 78.5f, 85.8f, 78.5f, 87.6f)
            cubicTo(78.5f, 89.2f, 77.3f, 90.0f, 75.6f, 90.0f)
            lineTo(24.4f, 90.0f)
            cubicTo(22.7f, 90.0f, 21.5f, 89.2f, 21.5f, 87.6f)
            cubicTo(21.5f, 85.8f, 21.9f, 83.9f, 23.2f, 82.0f)
            cubicTo(30.5f, 72.0f, 38.5f, 62.5f, 39.5f, 49.0f)
            close()
        }
        val unified = Path(head)
        unified.op(collar, Path.Op.UNION)
        unified.op(skirt, Path.Op.UNION)
        return unified
    }

    /**
     * 2. Neo Rook: 3 bold rectangular crenellations stepping smoothly into a sturdy flared tower (`y = 13..70.0`).
     */
    private fun buildRookBodyPath(): Path = Path().apply {
        moveTo(24.5f, 15.2f)
        cubicTo(24.5f, 13.8f, 25.5f, 13.0f, 26.8f, 13.0f)
        lineTo(35.6f, 13.0f)
        lineTo(35.6f, 22.8f)
        lineTo(43.4f, 22.8f)
        lineTo(43.4f, 13.0f)
        lineTo(56.6f, 13.0f)
        lineTo(56.6f, 22.8f)
        lineTo(64.4f, 22.8f)
        lineTo(64.4f, 13.0f)
        lineTo(73.2f, 13.0f)
        cubicTo(74.5f, 13.0f, 75.5f, 13.8f, 75.5f, 15.2f)
        lineTo(75.5f, 31.8f)
        cubicTo(75.5f, 34.4f, 73.0f, 36.4f, 69.0f, 38.8f)
        lineTo(73.4f, 68.0f)
        cubicTo(73.6f, 69.3f, 72.6f, 70.0f, 71.2f, 70.0f)
        lineTo(28.8f, 70.0f)
        cubicTo(27.4f, 70.0f, 26.4f, 69.3f, 26.6f, 68.0f)
        lineTo(31.0f, 38.8f)
        cubicTo(27.0f, 36.4f, 24.5f, 34.4f, 24.5f, 31.8f)
        close()
    }

    /**
     * 3. Neo Knight: Bold left-facing stylized chess horse silhouette (`y = 11.5..70.0`).
     */
    private fun buildKnightBodyPath(): Path = Path().apply {
        moveTo(27.0f, 70.0f)
        // Chest sweeping up into crisp under-jaw cut
        cubicTo(27.5f, 60.2f, 36.2f, 53.5f, 46.8f, 47.6f)
        // Underside of jaw sweeping out to rounded downturned snout
        cubicTo(38.6f, 49.0f, 30.8f, 51.8f, 25.0f, 50.8f)
        cubicTo(19.6f, 49.8f, 18.4f, 45.2f, 20.8f, 40.2f)
        // Forehead / nose bridge rising smoothly to crown
        cubicTo(25.6f, 31.2f, 33.6f, 24.2f, 41.2f, 19.6f)
        // Pointed triangular ear
        lineTo(43.2f, 11.5f)
        lineTo(52.4f, 18.8f)
        // Thick sweeping arched mane down right back to waist
        cubicTo(66.8f, 21.8f, 78.5f, 35.6f, 78.8f, 54.4f)
        cubicTo(78.9f, 61.2f, 77.1f, 66.4f, 75.2f, 68.8f)
        cubicTo(74.4f, 69.7f, 73.4f, 70.0f, 72.0f, 70.0f)
        close()
    }

    /**
     * 4. Neo Bishop: Circular top finial ball + plump almond/mitre teardrop body (`y = 9.2..70.0`).
     */
    private fun buildBishopBodyPath(): Path {
        val finial = Path().apply {
            addCircle(50.0f, 14.5f, 5.4f, Path.Direction.CW)
        }
        val mitre = Path().apply {
            moveTo(50.0f, 19.2f)
            cubicTo(64.8f, 27.6f, 74.6f, 41.8f, 72.8f, 56.4f)
            cubicTo(71.9f, 63.0f, 70.1f, 67.2f, 68.5f, 69.0f)
            cubicTo(67.7f, 69.7f, 66.8f, 70.0f, 65.5f, 70.0f)
            lineTo(34.5f, 70.0f)
            cubicTo(33.2f, 70.0f, 32.3f, 69.7f, 31.5f, 69.0f)
            cubicTo(29.9f, 67.2f, 28.1f, 63.0f, 27.2f, 56.4f)
            cubicTo(25.4f, 41.8f, 35.2f, 27.6f, 50.0f, 19.2f)
            close()
        }
        val unified = Path(mitre)
        unified.op(finial, Path.Op.UNION)
        return unified
    }

    /**
     * 5. Neo Queen: Bold 5-point splayed crown with circular tip pearls and smooth rounded valleys (`y = 11.2..70.0`).
     */
    private fun buildQueenBodyPath(): Path {
        val crown = Path().apply {
            moveTo(17.2f, 31.0f)
            lineTo(29.6f, 48.2f)
            quadTo(31.2f, 50.4f, 32.0f, 47.6f)
            lineTo(33.2f, 21.8f)
            lineTo(42.2f, 45.6f)
            quadTo(43.2f, 48.0f, 44.2f, 45.4f)
            lineTo(50.0f, 17.8f)
            lineTo(55.8f, 45.4f)
            quadTo(56.8f, 48.0f, 57.8f, 45.6f)
            lineTo(66.8f, 21.8f)
            lineTo(68.0f, 47.6f)
            quadTo(68.8f, 50.4f, 70.4f, 48.2f)
            lineTo(82.8f, 31.0f)
            lineTo(73.4f, 68.3f)
            cubicTo(73.1f, 69.5f, 72.2f, 70.0f, 70.8f, 70.0f)
            lineTo(29.2f, 70.0f)
            cubicTo(27.8f, 70.0f, 26.9f, 69.5f, 26.6f, 68.3f)
            close()
        }
        val unified = Path(crown)
        val pearls = arrayOf(
            16.5f to 28.8f,
            33.0f to 19.8f,
            50.0f to 15.8f,
            67.0f to 19.8f,
            83.5f to 28.8f
        )
        for ((px, py) in pearls) {
            val pearlPath = Path().apply {
                addCircle(px, py, 4.7f, Path.Direction.CW)
            }
            unified.op(pearlPath, Path.Op.UNION)
        }
        return unified
    }

    /**
     * 6. Neo King: Chunky top cross (`+`) + wide plump double-lobed heart/apple crown (`y = 9.5..70.0`).
     */
    private fun buildKingBodyPath(): Path {
        val crossVert = Path().apply {
            addRoundRect(RectF(45.8f, 9.5f, 54.2f, 31.8f), 2.0f, 2.0f, Path.Direction.CW)
        }
        val crossHoriz = Path().apply {
            addRoundRect(RectF(39.0f, 14.2f, 61.0f, 21.8f), 2.0f, 2.0f, Path.Direction.CW)
        }
        val lobes = Path().apply {
            moveTo(50.0f, 32.0f)
            cubicTo(57.2f, 25.0f, 77.0f, 25.0f, 82.6f, 38.6f)
            cubicTo(86.0f, 47.2f, 79.4f, 59.4f, 73.0f, 68.6f)
            cubicTo(72.3f, 69.6f, 71.4f, 70.0f, 70.0f, 70.0f)
            lineTo(30.0f, 70.0f)
            cubicTo(28.6f, 70.0f, 27.7f, 69.6f, 27.0f, 68.6f)
            cubicTo(20.6f, 59.4f, 14.0f, 47.2f, 17.4f, 38.6f)
            cubicTo(23.0f, 25.0f, 42.8f, 25.0f, 50.0f, 32.0f)
            close()
        }
        val unified = Path(lobes)
        unified.op(crossVert, Path.Op.UNION)
        unified.op(crossHoriz, Path.Op.UNION)
        return unified
    }

    /**
     * Subtle vertical inner crown cleft between the King's two shoulders (`y = 36..56`).
     * Rendered as a true transparent negative-space cutout on Black, and crisp `#2E2E2E` arch on White.
     */
    private fun buildKingCenterCleftPath(): Path = Path().apply {
        moveTo(50.0f, 36.2f)
        cubicTo(53.4f, 40.4f, 53.8f, 48.6f, 50.0f, 56.0f)
        cubicTo(46.2f, 48.6f, 46.6f, 40.4f, 50.0f, 36.2f)
        close()
    }
}
