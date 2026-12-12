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
 * Matches the classic Chess.com Tournament Green + Neo visual specification:
 * - **White (`wP..wK`):** Pure `#FFFFFF` fill, subtle flat 2-tone right-edge shading (`#DFDFDF`),
 *   and crisp uniform charcoal outline (`#2B2B2B`, `2.5f` in a `100x100` normalized viewport).
 * - **Black (`bP..bK`):** Matte deep charcoal `#3B3B3B` fill, subtle darker right-side shade (`#282828`),
 *   crisp `#222222` edge, and **true transparent negative-space cutouts** (`PorterDuff.Mode.CLEAR`
 *   plus disjoint body/pedestal paths) so the green/cream board square shows cleanly through the
 *   horizontal base gap, Bishop diagonal slash, Knight eye, and King inner crown cleft.
 * - **Pedestal Base:** Signature detached flat-bottomed, softly domed base (`y = 77..89.5`) separated
 *   by a crisp horizontal gap (`y = 71.5..77`) on Rook, Knight, Bishop, Queen, and King; unified smooth
 *   bell silhouette on Pawn.
 */
object ChessPieceSpriteCache {
    private const val DEFAULT_SPRITE_SIZE = 256

    private data class SizedSpriteKey(val piece: ChessPieceInfo, val sizeBucketPx: Int)

    private val cache = ConcurrentHashMap<SizedSpriteKey, ImageBitmap>()

    private fun quantizeSize(requestedPx: Int): Int = when {
        requestedPx <= 96 -> 128
        requestedPx <= 192 -> 256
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

    private fun renderNeoPieceSprite(piece: ChessPieceInfo, sizePx: Int): ImageBitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bmp)
        val scale = sizePx / 100f
        val isWhite = piece.side == ChessSide.WHITE

        // Scale normalized 100x100 coordinate space cleanly to the target bitmap pixels
        canvas.save()
        canvas.scale(scale, scale)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = if (isWhite) 0xFFFFFFFF.toInt() else 0xFF3B3B3B.toInt()
        }
        val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = if (isWhite) 0xFFDFDFDF.toInt() else 0xFF282828.toInt()
        }
        val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = if (isWhite) 2.55f else 1.55f
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            color = if (isWhite) 0xFF2B2B2B.toInt() else 0xFF222222.toInt()
        }
        val detailFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = 0xFF2B2B2B.toInt()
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

        // 1. Render main body with flat 2-tone right-edge shading & clean outline
        drawShadedShape(
            canvas = canvas,
            shape = bodyPath,
            fillPaint = fillPaint,
            shadePaint = shadePaint,
            outlinePaint = outlinePaint,
            shadeShiftX = 5.4f,
            shadeShiftY = 1.4f
        )

        // 2. Render detached Neo pedestal base (leaves true transparent negative-space gap at y = 71.5..77.0)
        if (basePath != null) {
            drawShadedShape(
                canvas = canvas,
                shape = basePath,
                fillPaint = fillPaint,
                shadePaint = shadePaint,
                outlinePaint = outlinePaint,
                shadeShiftX = 6.2f,
                shadeShiftY = 1.8f
            )
        }

        // 3. Apply signature Neo piece cutouts & crisp details
        when (piece.type) {
            ChessPieceType.KNIGHT -> {
                if (isWhite) {
                    canvas.drawCircle(38.5f, 33.0f, 3.1f, detailFillPaint)
                } else {
                    // True transparent eye cutout so the green/cream square peeks through
                    canvas.drawCircle(38.5f, 33.0f, 3.2f, clearPaint)
                }
            }

            ChessPieceType.BISHOP -> {
                val slashPath = Path().apply {
                    moveTo(67.5f, 34.0f)
                    lineTo(49.5f, 50.8f)
                }
                if (isWhite) {
                    // Cut out the diagonal notch cleanly, then draw crisp #2B2B2B mitre slash
                    val whiteSlashOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 5.6f
                        strokeCap = Paint.Cap.ROUND
                        color = 0xFF2B2B2B.toInt()
                    }
                    canvas.drawPath(slashPath, whiteSlashOutline)
                } else {
                    // True transparent diagonal mitre slash cutout slicing cleanly from right edge inward
                    clearStrokePaint.strokeWidth = 6.0f
                    canvas.drawPath(slashPath, clearStrokePaint)
                }
            }

            ChessPieceType.KING -> {
                val cleftPath = buildKingCenterCleftPath()
                if (isWhite) {
                    // Subtle clean vertical center cleft contour inside the upper crown lobe
                    val cleftStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 2.4f
                        strokeJoin = Paint.Join.ROUND
                        strokeCap = Paint.Cap.ROUND
                        color = 0xFF2B2B2B.toInt()
                    }
                    canvas.drawPath(cleftPath, cleftStroke)
                } else {
                    // True transparent inner center cleft cutout matching the reference Black King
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

        // Flat right-edge crescent shadow (identical studio-grade 2-tone style across every curve)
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
     * Signature Neo detached horizontal pedestal base (`y = 77.0..89.5`, width `64`).
     * Flat bottom with crisp rounded top shoulders, separated from body by `5.5` transparent units.
     */
    private fun buildDetachedPedestalPath(): Path = Path().apply {
        moveTo(18.0f, 87.2f)
        cubicTo(18.0f, 80.0f, 22.8f, 77.0f, 30.0f, 77.0f)
        lineTo(70.0f, 77.0f)
        cubicTo(77.2f, 77.0f, 82.0f, 80.0f, 82.0f, 87.2f)
        cubicTo(82.0f, 88.8f, 80.8f, 89.5f, 79.2f, 89.5f)
        lineTo(20.8f, 89.5f)
        cubicTo(19.2f, 89.5f, 18.0f, 88.8f, 18.0f, 87.2f)
        close()
    }

    /**
     * 1. Neo Pawn: Unified smooth bell silhouette (NO detached base gap).
     * Spherical head `(50, 30, r=14.2)`, soft neck collar, smoothly flared bell skirt to flat `y = 89.5`.
     */
    private fun buildPawnBodyPath(): Path {
        val head = Path().apply {
            addCircle(50.0f, 30.5f, 14.2f, Path.Direction.CW)
        }
        val collar = Path().apply {
            addRoundRect(RectF(35.0f, 42.5f, 65.0f, 50.5f), 4.0f, 4.0f, Path.Direction.CW)
        }
        val skirt = Path().apply {
            moveTo(39.0f, 48.0f)
            lineTo(61.0f, 48.0f)
            cubicTo(61.8f, 62.0f, 70.5f, 71.0f, 78.2f, 81.5f)
            cubicTo(79.6f, 83.4f, 80.0f, 85.4f, 80.0f, 87.2f)
            cubicTo(80.0f, 88.8f, 78.8f, 89.5f, 77.2f, 89.5f)
            lineTo(22.8f, 89.5f)
            cubicTo(21.2f, 89.5f, 20.0f, 88.8f, 20.0f, 87.2f)
            cubicTo(20.0f, 85.4f, 20.4f, 83.4f, 21.8f, 81.5f)
            cubicTo(29.5f, 71.0f, 38.2f, 62.0f, 39.0f, 48.0f)
            close()
        }
        val unified = Path(head)
        unified.op(collar, Path.Op.UNION)
        unified.op(skirt, Path.Op.UNION)
        return unified
    }

    /**
     * 2. Neo Rook: 3 bold rectangular crenellations stepping smoothly into a sturdy flared tower (`y = 14..71.5`).
     */
    private fun buildRookBodyPath(): Path = Path().apply {
        // Left merlon
        moveTo(25.0f, 16.0f)
        cubicTo(25.0f, 14.6f, 26.0f, 14.0f, 27.2f, 14.0f)
        lineTo(35.8f, 14.0f)
        lineTo(35.8f, 23.5f)
        // Left notch
        lineTo(43.5f, 23.5f)
        lineTo(43.5f, 14.0f)
        // Center merlon
        lineTo(56.5f, 14.0f)
        lineTo(56.5f, 23.5f)
        // Right notch
        lineTo(64.2f, 23.5f)
        lineTo(64.2f, 14.0f)
        // Right merlon
        lineTo(72.8f, 14.0f)
        cubicTo(74.0f, 14.0f, 75.0f, 14.6f, 75.0f, 16.0f)
        lineTo(75.0f, 32.5f)
        cubicTo(75.0f, 35.0f, 72.5f, 37.0f, 68.5f, 39.5f)
        // Right tower wall flaring cleanly to waist
        lineTo(73.0f, 69.5f)
        cubicTo(73.2f, 70.8f, 72.2f, 71.5f, 70.8f, 71.5f)
        lineTo(29.2f, 71.5f)
        cubicTo(27.8f, 71.5f, 26.8f, 70.8f, 27.0f, 69.5f)
        // Left tower wall
        lineTo(31.5f, 39.5f)
        cubicTo(27.5f, 37.0f, 25.0f, 35.0f, 25.0f, 32.5f)
        close()
    }

    /**
     * 3. Neo Knight: Bold left-facing stylized chess horse silhouette (`y = 12.5..71.5`).
     */
    private fun buildKnightBodyPath(): Path = Path().apply {
        moveTo(27.5f, 71.5f)
        // Chest curving up into crisp under-jaw cut
        cubicTo(28.0f, 61.5f, 36.5f, 54.5f, 47.0f, 48.5f)
        // Underside of jaw sweeping out to rounded snout
        cubicTo(39.0f, 50.0f, 31.0f, 52.8f, 25.2f, 51.8f)
        cubicTo(20.0f, 50.8f, 18.8f, 46.2f, 21.2f, 41.2f)
        // Forehead / nose bridge rising smoothly to crown
        cubicTo(25.8f, 32.2f, 33.8f, 25.2f, 41.5f, 20.5f)
        // Pointed triangular ear
        lineTo(43.2f, 12.5f)
        lineTo(52.5f, 19.8f)
        // Thick sweeping arched mane down right back to waist
        cubicTo(66.5f, 22.8f, 78.2f, 36.5f, 78.5f, 55.5f)
        cubicTo(78.6f, 62.5f, 76.8f, 67.8f, 74.8f, 70.2f)
        cubicTo(74.0f, 71.2f, 73.0f, 71.5f, 71.5f, 71.5f)
        close()
    }

    /**
     * 4. Neo Bishop: Circular top finial ball + plump almond/mitre teardrop body (`y = 10..71.5`).
     */
    private fun buildBishopBodyPath(): Path {
        val finial = Path().apply {
            addCircle(50.0f, 15.8f, 5.6f, Path.Direction.CW)
        }
        val mitre = Path().apply {
            moveTo(50.0f, 20.5f)
            cubicTo(64.5f, 29.0f, 74.2f, 43.0f, 72.5f, 57.5f)
            cubicTo(71.6f, 64.2f, 69.8f, 68.5f, 68.2f, 70.5f)
            cubicTo(67.4f, 71.2f, 66.5f, 71.5f, 65.2f, 71.5f)
            lineTo(34.8f, 71.5f)
            cubicTo(33.5f, 71.5f, 32.6f, 71.2f, 31.8f, 70.5f)
            cubicTo(30.2f, 68.5f, 28.4f, 64.2f, 27.5f, 57.5f)
            cubicTo(25.8f, 43.0f, 35.5f, 29.0f, 50.0f, 20.5f)
            close()
        }
        val unified = Path(mitre)
        unified.op(finial, Path.Op.UNION)
        return unified
    }

    /**
     * 5. Neo Queen: Bold 5-point splayed crown with circular tip pearls and deep smooth valleys (`y = 13..71.5`).
     */
    private fun buildQueenBodyPath(): Path {
        val crown = Path().apply {
            moveTo(17.5f, 32.0f)
            lineTo(31.5f, 51.0f)
            lineTo(33.5f, 22.5f)
            lineTo(43.5f, 48.0f)
            lineTo(50.0f, 18.5f)
            lineTo(56.5f, 48.0f)
            lineTo(66.5f, 22.5f)
            lineTo(68.5f, 51.0f)
            lineTo(82.5f, 32.0f)
            lineTo(73.2f, 69.8f)
            cubicTo(72.9f, 71.0f, 72.0f, 71.5f, 70.6f, 71.5f)
            lineTo(29.4f, 71.5f)
            cubicTo(28.0f, 71.5f, 27.1f, 71.0f, 26.8f, 69.8f)
            close()
        }
        val unified = Path(crown)
        val pearls = arrayOf(
            16.5f to 29.5f,
            33.2f to 20.5f,
            50.0f to 16.5f,
            66.8f to 20.5f,
            83.5f to 29.5f
        )
        for ((px, py) in pearls) {
            val pearlPath = Path().apply {
                addCircle(px, py, 4.9f, Path.Direction.CW)
            }
            unified.op(pearlPath, Path.Op.UNION)
        }
        return unified
    }

    /**
     * 6. Neo King: Chunky top cross (`+`) + wide plump double-lobed heart/apple crown (`y = 10..71.5`).
     */
    private fun buildKingBodyPath(): Path {
        val crossVert = Path().apply {
            addRoundRect(RectF(45.8f, 10.5f, 54.2f, 32.5f), 2.0f, 2.0f, Path.Direction.CW)
        }
        val crossHoriz = Path().apply {
            addRoundRect(RectF(39.2f, 15.2f, 60.8f, 22.8f), 2.0f, 2.0f, Path.Direction.CW)
        }
        val lobes = Path().apply {
            moveTo(50.0f, 33.0f)
            // Right plump crown shoulder curving out & tapering smoothly to waist
            cubicTo(57.0f, 26.0f, 76.5f, 26.0f, 82.0f, 39.5f)
            cubicTo(85.5f, 48.2f, 79.0f, 60.5f, 72.8f, 70.0f)
            cubicTo(72.1f, 71.1f, 71.2f, 71.5f, 69.8f, 71.5f)
            lineTo(30.2f, 71.5f)
            cubicTo(28.8f, 71.5f, 27.9f, 71.1f, 27.2f, 70.0f)
            // Left plump crown shoulder mirroring symmetrically
            cubicTo(21.0f, 60.5f, 14.5f, 48.2f, 18.0f, 39.5f)
            cubicTo(23.5f, 26.0f, 43.0f, 26.0f, 50.0f, 33.0f)
            close()
        }
        val unified = Path(lobes)
        unified.op(crossVert, Path.Op.UNION)
        unified.op(crossHoriz, Path.Op.UNION)
        return unified
    }

    /**
     * Subtle vertical inner crown cleft between the King's two shoulders (`y = 37..57`).
     * Rendered as a true transparent negative-space cutout on Black, and crisp `#2B2B2B` arch on White.
     */
    private fun buildKingCenterCleftPath(): Path = Path().apply {
        moveTo(50.0f, 37.5f)
        cubicTo(53.2f, 41.5f, 53.6f, 49.5f, 50.0f, 56.5f)
        cubicTo(46.4f, 49.5f, 46.8f, 41.5f, 50.0f, 37.5f)
        close()
    }
}
