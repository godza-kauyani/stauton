package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.R
import com.example.chess.Piece
import com.example.chess.PieceColor
import com.example.chess.PieceType
import com.example.ui.theme.PieceSetStyle
import kotlin.math.roundToInt

private object NeoPieceBitmapCache {
    @Volatile
    private var bitmaps: Map<Pair<PieceType, PieceColor>, ImageBitmap>? = null

    fun getOrLoad(resources: android.content.res.Resources): Map<Pair<PieceType, PieceColor>, ImageBitmap> {
        bitmaps?.let { return it }
        return synchronized(this) {
            bitmaps?.let { return it }
            mapOf(
                (PieceType.PAWN to PieceColor.WHITE) to ImageBitmap.imageResource(resources, R.drawable.piece_neo_wp),
                (PieceType.ROOK to PieceColor.WHITE) to ImageBitmap.imageResource(resources, R.drawable.piece_neo_wr),
                (PieceType.KNIGHT to PieceColor.WHITE) to ImageBitmap.imageResource(resources, R.drawable.piece_neo_wn),
                (PieceType.BISHOP to PieceColor.WHITE) to ImageBitmap.imageResource(resources, R.drawable.piece_neo_wb),
                (PieceType.QUEEN to PieceColor.WHITE) to ImageBitmap.imageResource(resources, R.drawable.piece_neo_wq),
                (PieceType.KING to PieceColor.WHITE) to ImageBitmap.imageResource(resources, R.drawable.piece_neo_wk),
                (PieceType.PAWN to PieceColor.BLACK) to ImageBitmap.imageResource(resources, R.drawable.piece_neo_bp),
                (PieceType.ROOK to PieceColor.BLACK) to ImageBitmap.imageResource(resources, R.drawable.piece_neo_br),
                (PieceType.KNIGHT to PieceColor.BLACK) to ImageBitmap.imageResource(resources, R.drawable.piece_neo_bn),
                (PieceType.BISHOP to PieceColor.BLACK) to ImageBitmap.imageResource(resources, R.drawable.piece_neo_bb),
                (PieceType.QUEEN to PieceColor.BLACK) to ImageBitmap.imageResource(resources, R.drawable.piece_neo_bq),
                (PieceType.KING to PieceColor.BLACK) to ImageBitmap.imageResource(resources, R.drawable.piece_neo_bk)
            ).also { bitmaps = it }
        }
    }
}

@Composable
fun rememberNeoPieceBitmaps(): Map<Pair<PieceType, PieceColor>, ImageBitmap> {
    val resources = LocalContext.current.resources
    return remember(resources) { NeoPieceBitmapCache.getOrLoad(resources) }
}

private data class PiecePalette(
    val fillTop: Color,
    val fillBottom: Color,
    val stroke: Color,
    val detail: Color,
    val shadow: Color,
    val strokeWidthRatio: Float
)

private fun paletteFor(color: PieceColor, style: PieceSetStyle): PiecePalette {
    val isWhite = color == PieceColor.WHITE
    return when (style) {
        PieceSetStyle.STAUNTON -> if (isWhite) {
            PiecePalette(Color(0xFFFCFBF7), Color(0xFFE7E2D5), Color(0xFF1E1E1C), Color(0xFF2B2B28), Color(0x42000000), 3.0f)
        } else {
            PiecePalette(Color(0xFF333538), Color(0xFF151618), Color(0xFF0A0A0B), Color(0xFFDCD8CE), Color(0x52000000), 2.8f)
        }
        PieceSetStyle.NEO -> if (isWhite) {
            PiecePalette(Color(0xFFFFFFFF), Color(0xFFECEFF1), Color(0xFF263238), Color(0xFF455A64), Color(0x30000000), 3.4f)
        } else {
            PiecePalette(Color(0xFF3A4149), Color(0xFF1E2328), Color(0xFF111417), Color(0xFFB0BEC5), Color(0x44000000), 3.2f)
        }
        PieceSetStyle.MINIMAL -> if (isWhite) {
            PiecePalette(Color(0xFFFDFBF6), Color(0xFFF3EFE4), Color(0xFF242422), Color(0xFF242422), Color(0x28000000), 2.4f)
        } else {
            PiecePalette(Color(0xFF212422), Color(0xFF161817), Color(0xFFE9E4D8), Color(0xFFE9E4D8), Color(0x38000000), 2.2f)
        }
        PieceSetStyle.IVORY_EBONY -> if (isWhite) {
            PiecePalette(Color(0xFFFDF3DC), Color(0xFFE2C899), Color(0xFF3D2817), Color(0xFF5C3D23), Color(0x45120A04), 3.0f)
        } else {
            PiecePalette(Color(0xFF2C231D), Color(0xFF15100D), Color(0xFF0B0806), Color(0xFFE0B262), Color(0x55000000), 2.8f)
        }
    }
}

@Composable
fun ChessPieceIcon(
    piece: Piece,
    style: PieceSetStyle,
    modifier: Modifier = Modifier
) {
    val neoBitmaps = if (style == PieceSetStyle.NEO) rememberNeoPieceBitmaps() else null
    Canvas(modifier = modifier) {
        val side = minOf(size.width, size.height)
        drawChessPiece(
            piece = piece,
            style = style,
            topLeft = Offset((size.width - side) / 2f, (size.height - side) / 2f),
            squareSize = side,
            alpha = 1f,
            neoBitmaps = neoBitmaps
        )
    }
}

fun DrawScope.drawChessPiece(
    piece: Piece,
    style: PieceSetStyle,
    topLeft: Offset,
    squareSize: Float,
    alpha: Float = 1f,
    neoBitmaps: Map<Pair<PieceType, PieceColor>, ImageBitmap>? = null
) {
    if (style == PieceSetStyle.NEO) {
        val bmp = neoBitmaps?.get(piece.type to piece.color)
        if (bmp != null) {
            val sz = squareSize.roundToInt().coerceAtLeast(1)
            drawImage(
                image = bmp,
                dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()),
                dstSize = IntSize(sz, sz),
                alpha = alpha,
                filterQuality = FilterQuality.High
            )
            return
        }
    }
    val scale = squareSize / 100f
    withTransform({
        translate(left = topLeft.x, top = topLeft.y)
        scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
    }) {
        if (style == PieceSetStyle.NEO) {
            drawNeoPiece(piece.type, piece.color, alpha)
            return@withTransform
        }

        val pal = paletteFor(piece.color, style)
        // Soft ground shadow for non-Neo sets
        drawOval(
            color = pal.shadow.copy(alpha = pal.shadow.alpha * alpha),
            topLeft = Offset(18f, 84f),
            size = Size(64f, 11f)
        )

        val fillBrush = Brush.verticalGradient(
            colors = listOf(pal.fillTop.copy(alpha = alpha), pal.fillBottom.copy(alpha = alpha)),
            startY = 10f,
            endY = 90f
        )
        val stroke = Stroke(
            width = pal.strokeWidthRatio,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        val detailStroke = Stroke(
            width = 2.0f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )

        if (style == PieceSetStyle.MINIMAL) {
            drawMinimalPiece(piece.type, fillBrush, pal.stroke.copy(alpha = alpha), pal.detail.copy(alpha = alpha), stroke)
        } else {
            when (piece.type) {
                PieceType.PAWN -> drawPawn(fillBrush, pal.stroke.copy(alpha = alpha), pal.detail.copy(alpha = alpha), stroke, detailStroke, false)
                PieceType.ROOK -> drawRook(fillBrush, pal.stroke.copy(alpha = alpha), pal.detail.copy(alpha = alpha), stroke, detailStroke, false)
                PieceType.KNIGHT -> drawKnight(fillBrush, pal.stroke.copy(alpha = alpha), pal.detail.copy(alpha = alpha), stroke, detailStroke, false)
                PieceType.BISHOP -> drawBishop(fillBrush, pal.stroke.copy(alpha = alpha), pal.detail.copy(alpha = alpha), stroke, detailStroke, false)
                PieceType.QUEEN -> drawQueen(fillBrush, pal.stroke.copy(alpha = alpha), pal.detail.copy(alpha = alpha), stroke, detailStroke, false)
                PieceType.KING -> drawKing(fillBrush, pal.stroke.copy(alpha = alpha), pal.detail.copy(alpha = alpha), stroke, detailStroke, false)
            }
        }
    }
}

private fun DrawScope.fillAndStroke(path: Path, brush: Brush, strokeColor: Color, stroke: Stroke) {
    drawPath(path, brush = brush, style = Fill)
    drawPath(path, color = strokeColor, style = stroke)
}

private fun DrawScope.drawPedestal(brush: Brush, strokeColor: Color, detailColor: Color, stroke: Stroke, detail: Stroke, left: Float = 22f, right: Float = 78f) {
    val base = Path().apply {
        moveTo(left, 86f)
        lineTo(right, 86f)
        cubicTo(right, 79f, right - 5f, 76f, right - 8f, 75f)
        lineTo(left + 8f, 75f)
        cubicTo(left + 5f, 76f, left, 79f, left, 86f)
        close()
    }
    fillAndStroke(base, brush, strokeColor, stroke)
    drawLine(detailColor, Offset(left + 5f, 80.5f), Offset(right - 5f, 80.5f), strokeWidth = detail.width, cap = StrokeCap.Round)
}

private fun DrawScope.drawPawn(brush: Brush, strokeColor: Color, detailColor: Color, stroke: Stroke, detail: Stroke, neo: Boolean) {
    val body = Path().apply {
        moveTo(27f, 86f)
        lineTo(73f, 86f)
        cubicTo(73f, 76f, 64f, 69f, 59f, 60f)
        cubicTo(57f, 55f, 56f, 49f, 58f, 45f)
        lineTo(42f, 45f)
        cubicTo(44f, 49f, 43f, 55f, 41f, 60f)
        cubicTo(36f, 69f, 27f, 76f, 27f, 86f)
        close()
    }
    fillAndStroke(body, brush, strokeColor, stroke)

    // Collar
    val collar = Path().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(36f, 40f, 64f, 47f), CornerRadius(3.5f, 3.5f)))
    }
    fillAndStroke(collar, brush, strokeColor, stroke)

    // Head
    val headR = if (neo) 14.5f else 13f
    drawCircle(brush, radius = headR, center = Offset(50f, 29f))
    drawCircle(strokeColor, radius = headR, center = Offset(50f, 29f), style = stroke)

    if (!neo) {
        drawLine(detailColor, Offset(32f, 79f), Offset(68f, 79f), strokeWidth = detail.width, cap = StrokeCap.Round)
        drawLine(detailColor, Offset(41f, 65f), Offset(59f, 65f), strokeWidth = detail.width * 0.85f, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawRook(brush: Brush, strokeColor: Color, detailColor: Color, stroke: Stroke, detail: Stroke, neo: Boolean) {
    val tower = Path().apply {
        moveTo(31f, 75f)
        lineTo(34f, 41f)
        lineTo(66f, 41f)
        lineTo(69f, 75f)
        close()
    }
    fillAndStroke(tower, brush, strokeColor, stroke)

    val crown = Path().apply {
        moveTo(26f, 41f)
        lineTo(26f, 20f)
        lineTo(36f, 20f)
        lineTo(36f, 28f)
        lineTo(44f, 28f)
        lineTo(44f, 20f)
        lineTo(56f, 20f)
        lineTo(56f, 28f)
        lineTo(64f, 28f)
        lineTo(64f, 20f)
        lineTo(74f, 20f)
        lineTo(74f, 41f)
        lineTo(66f, 46f)
        lineTo(34f, 46f)
        close()
    }
    fillAndStroke(crown, brush, strokeColor, stroke)
    drawPedestal(brush, strokeColor, detailColor, stroke, detail, left = 22f, right = 78f)

    drawLine(detailColor, Offset(30f, 40f), Offset(70f, 40f), strokeWidth = detail.width, cap = StrokeCap.Round)
    drawLine(detailColor, Offset(34f, 69f), Offset(66f, 69f), strokeWidth = detail.width, cap = StrokeCap.Round)
    if (!neo) {
        drawLine(detailColor, Offset(34f, 47f), Offset(66f, 47f), strokeWidth = detail.width * 0.85f, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawKnight(brush: Brush, strokeColor: Color, detailColor: Color, stroke: Stroke, detail: Stroke, neo: Boolean) {
    val horse = Path().apply {
        moveTo(30f, 76f)
        cubicTo(30f, 61f, 38f, 52f, 42f, 46f)
        // Chin / jaw
        cubicTo(36f, 48f, 29f, 53f, 24f, 52f)
        cubicTo(20f, 51f, 18f, 46f, 21f, 41f)
        // Snout / nose bridge
        cubicTo(24f, 36f, 31f, 29f, 36f, 24f)
        // Ear
        lineTo(37f, 15f)
        lineTo(46f, 21f)
        // Forehead / crest
        cubicTo(53f, 16f, 65f, 19f, 71f, 29f)
        // Arched mane down the back
        cubicTo(78f, 41f, 78f, 59f, 72f, 76f)
        close()
    }
    fillAndStroke(horse, brush, strokeColor, stroke)
    drawPedestal(brush, strokeColor, detailColor, stroke, detail, left = 22f, right = 78f)

    // Eye & nostril
    drawCircle(detailColor, radius = if (neo) 2.5f else 2.2f, center = Offset(38f, 31f))
    drawCircle(detailColor, radius = 1.6f, center = Offset(25f, 45f))

    // Mane detail arc
    val mane = Path().apply {
        moveTo(52f, 24f)
        cubicTo(64f, 27f, 70f, 43f, 66f, 68f)
    }
    drawPath(mane, color = detailColor, style = detail)
    if (!neo) {
        val jaw = Path().apply {
            moveTo(41f, 45f)
            cubicTo(45f, 42f, 48f, 39f, 48f, 35f)
        }
        drawPath(jaw, color = detailColor, style = detail)
    }
}

private fun DrawScope.drawBishop(brush: Brush, strokeColor: Color, detailColor: Color, stroke: Stroke, detail: Stroke, neo: Boolean) {
    val body = Path().apply {
        moveTo(31f, 76f)
        cubicTo(34f, 66f, 39f, 60f, 40f, 54f)
        lineTo(60f, 54f)
        cubicTo(61f, 60f, 66f, 66f, 69f, 76f)
        close()
    }
    fillAndStroke(body, brush, strokeColor, stroke)

    val mitre = Path().apply {
        moveTo(37f, 54f)
        cubicTo(30f, 44f, 33f, 27f, 50f, 18f)
        cubicTo(67f, 27f, 70f, 44f, 63f, 54f)
        close()
    }
    fillAndStroke(mitre, brush, strokeColor, stroke)

    // Top finial orb
    drawCircle(brush, radius = 5f, center = Offset(50f, 14f))
    drawCircle(strokeColor, radius = 5f, center = Offset(50f, 14f), style = stroke)

    // Collar
    val collar = Path().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(35f, 51f, 65f, 57.5f), CornerRadius(3f, 3f)))
    }
    fillAndStroke(collar, brush, strokeColor, stroke)
    drawPedestal(brush, strokeColor, detailColor, stroke, detail, left = 22f, right = 78f)

    // Iconic mitre diagonal cut & cross
    drawLine(detailColor, Offset(52f, 27f), Offset(62f, 37f), strokeWidth = if (neo) 3.2f else 2.8f, cap = StrokeCap.Round)
    drawLine(detailColor, Offset(50f, 33f), Offset(50f, 45f), strokeWidth = detail.width, cap = StrokeCap.Round)
    drawLine(detailColor, Offset(44f, 39f), Offset(56f, 39f), strokeWidth = detail.width, cap = StrokeCap.Round)
    drawLine(detailColor, Offset(36f, 69f), Offset(64f, 69f), strokeWidth = detail.width, cap = StrokeCap.Round)
}

private fun DrawScope.drawQueen(brush: Brush, strokeColor: Color, detailColor: Color, stroke: Stroke, detail: Stroke, neo: Boolean) {
    val crown = Path().apply {
        moveTo(27f, 75f)
        lineTo(16f, 32f)
        lineTo(35f, 51f)
        lineTo(34f, 24f)
        lineTo(46f, 47f)
        lineTo(50f, 19f)
        lineTo(54f, 47f)
        lineTo(66f, 24f)
        lineTo(65f, 51f)
        lineTo(84f, 32f)
        lineTo(73f, 75f)
        close()
    }
    fillAndStroke(crown, brush, strokeColor, stroke)

    val tips = listOf(
        Offset(15f, 29f),
        Offset(33f, 21f),
        Offset(50f, 16f),
        Offset(67f, 21f),
        Offset(85f, 29f)
    )
    for (t in tips) {
        drawCircle(brush, radius = 4.2f, center = t)
        drawCircle(strokeColor, radius = 4.2f, center = t, style = stroke)
    }

    drawPedestal(brush, strokeColor, detailColor, stroke, detail, left = 21f, right = 79f)
    drawLine(detailColor, Offset(30f, 67f), Offset(70f, 67f), strokeWidth = detail.width, cap = StrokeCap.Round)
    if (!neo) {
        drawLine(detailColor, Offset(33f, 60f), Offset(67f, 60f), strokeWidth = detail.width * 0.85f, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawKing(brush: Brush, strokeColor: Color, detailColor: Color, stroke: Stroke, detail: Stroke, neo: Boolean) {
    // Top cross
    val cross = Path().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(46.5f, 9f, 53.5f, 27f), CornerRadius(2f, 2f)))
        addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(41f, 14f, 59f, 20.5f), CornerRadius(2f, 2f)))
    }
    fillAndStroke(cross, brush, strokeColor, stroke)

    // Crown lobes
    val lobes = Path().apply {
        moveTo(27f, 74f)
        cubicTo(15f, 56f, 14f, 34f, 31f, 32f)
        cubicTo(40f, 31f, 46f, 38f, 50f, 45f)
        cubicTo(54f, 38f, 60f, 31f, 69f, 32f)
        cubicTo(86f, 34f, 85f, 56f, 73f, 74f)
        close()
    }
    fillAndStroke(lobes, brush, strokeColor, stroke)

    // Center dome
    val centerDome = Path().apply {
        moveTo(41f, 58f)
        cubicTo(39f, 40f, 43f, 27f, 50f, 27f)
        cubicTo(57f, 27f, 61f, 40f, 59f, 58f)
        close()
    }
    fillAndStroke(centerDome, brush, strokeColor, stroke)

    drawPedestal(brush, strokeColor, detailColor, stroke, detail, left = 21f, right = 79f)
    drawLine(detailColor, Offset(30f, 67f), Offset(70f, 67f), strokeWidth = detail.width, cap = StrokeCap.Round)
    drawLine(detailColor, Offset(50f, 33f), Offset(50f, 60f), strokeWidth = detail.width, cap = StrokeCap.Round)
    if (!neo) {
        drawLine(detailColor, Offset(32f, 60f), Offset(68f, 60f), strokeWidth = detail.width * 0.85f, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawMinimalPiece(type: PieceType, brush: Brush, strokeColor: Color, detailColor: Color, stroke: Stroke) {
    when (type) {
        PieceType.PAWN -> {
            val tri = Path().apply {
                moveTo(28f, 84f); lineTo(72f, 84f); lineTo(55f, 44f); lineTo(45f, 44f); close()
            }
            fillAndStroke(tri, brush, strokeColor, stroke)
            drawCircle(brush, radius = 13.5f, center = Offset(50f, 30f))
            drawCircle(strokeColor, radius = 13.5f, center = Offset(50f, 30f), style = stroke)
        }
        PieceType.ROOK -> {
            drawRoundRect(brush, Offset(24f, 74f), Size(52f, 11f), CornerRadius(3f, 3f))
            drawRoundRect(strokeColor, Offset(24f, 74f), Size(52f, 11f), CornerRadius(3f, 3f), style = stroke)
            drawRect(brush, Offset(33f, 38f), Size(34f, 36f))
            drawRect(strokeColor, Offset(33f, 38f), Size(34f, 36f), style = stroke)
            val top = Path().apply {
                moveTo(27f, 38f); lineTo(27f, 20f); lineTo(38f, 20f); lineTo(38f, 28f)
                lineTo(45f, 28f); lineTo(45f, 20f); lineTo(55f, 20f); lineTo(55f, 28f)
                lineTo(62f, 28f); lineTo(62f, 20f); lineTo(73f, 20f); lineTo(73f, 38f); close()
            }
            fillAndStroke(top, brush, strokeColor, stroke)
        }
        PieceType.KNIGHT -> {
            val geo = Path().apply {
                moveTo(24f, 84f); lineTo(76f, 84f); lineTo(76f, 74f); lineTo(66f, 74f)
                lineTo(72f, 34f); lineTo(54f, 16f); lineTo(22f, 38f); lineTo(30f, 50f)
                lineTo(48f, 43f); lineTo(32f, 74f); lineTo(24f, 74f); close()
            }
            fillAndStroke(geo, brush, strokeColor, stroke)
            drawCircle(detailColor, 2.8f, Offset(44f, 30f))
        }
        PieceType.BISHOP -> {
            drawRoundRect(brush, Offset(24f, 74f), Size(52f, 11f), CornerRadius(3f, 3f))
            drawRoundRect(strokeColor, Offset(24f, 74f), Size(52f, 11f), CornerRadius(3f, 3f), style = stroke)
            val diamond = Path().apply {
                moveTo(50f, 14f); lineTo(69f, 46f); lineTo(59f, 74f); lineTo(41f, 74f); lineTo(31f, 46f); close()
            }
            fillAndStroke(diamond, brush, strokeColor, stroke)
            drawLine(detailColor, Offset(49f, 28f), Offset(61f, 40f), strokeWidth = 3.2f, cap = StrokeCap.Round)
        }
        PieceType.QUEEN -> {
            drawRoundRect(brush, Offset(22f, 74f), Size(56f, 11f), CornerRadius(3f, 3f))
            drawRoundRect(strokeColor, Offset(22f, 74f), Size(56f, 11f), CornerRadius(3f, 3f), style = stroke)
            val crown = Path().apply {
                moveTo(28f, 74f); lineTo(18f, 26f); lineTo(38f, 48f); lineTo(50f, 18f)
                lineTo(62f, 48f); lineTo(82f, 26f); lineTo(72f, 74f); close()
            }
            fillAndStroke(crown, brush, strokeColor, stroke)
            drawCircle(detailColor, 3.8f, Offset(50f, 60f))
        }
        PieceType.KING -> {
            drawRoundRect(brush, Offset(22f, 74f), Size(56f, 11f), CornerRadius(3f, 3f))
            drawRoundRect(strokeColor, Offset(22f, 74f), Size(56f, 11f), CornerRadius(3f, 3f), style = stroke)
            drawRect(brush, Offset(30f, 34f), Size(40f, 40f))
            drawRect(strokeColor, Offset(30f, 34f), Size(40f, 40f), style = stroke)
            drawLine(detailColor, Offset(50f, 12f), Offset(50f, 30f), strokeWidth = 5f, cap = StrokeCap.Round)
            drawLine(detailColor, Offset(40f, 20f), Offset(60f, 20f), strokeWidth = 5f, cap = StrokeCap.Round)
            drawCircle(detailColor, 6f, Offset(50f, 54f), style = Stroke(3f))
        }
    }
}
