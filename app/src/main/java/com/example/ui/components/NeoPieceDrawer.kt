package com.example.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import com.example.chess.PieceColor
import com.example.chess.PieceType

private data class NeoColors(
    val base: Color,
    val shade: Color,
    val highlight: Color,
    val outline: Color,
    val seam: Color,
    val bevel: Color
)

private fun neoColors(color: PieceColor, alpha: Float): NeoColors =
    if (color == PieceColor.WHITE) {
        NeoColors(
            base = Color(0xFFF8F8F7).copy(alpha = alpha),
            shade = Color(0xFFD3D3D3).copy(alpha = alpha),
            highlight = Color(0xFFFFFFFF).copy(alpha = 0.55f * alpha),
            outline = Color(0xFF1D1B1A).copy(alpha = alpha),
            seam = Color(0xFF2B2928).copy(alpha = alpha),
            bevel = Color(0xFFFFFFFF).copy(alpha = 0.7f * alpha)
        )
    } else {
        NeoColors(
            base = Color(0xFF565352).copy(alpha = alpha),
            shade = Color(0xFF413E3D).copy(alpha = alpha),
            highlight = Color(0xFF6B6866).copy(alpha = 0.45f * alpha),
            outline = Color(0xFF191717).copy(alpha = alpha),
            seam = Color(0xFF1D1B1A).copy(alpha = alpha),
            bevel = Color(0xFF787574).copy(alpha = 0.55f * alpha)
        )
    }

/**
 * Draws crisp, two-tone cel-shaded Neo tournament chess pieces in a 0..100 coordinate space.
 * No blurry drop shadows; flat shaded right-side bevels clipped cleanly inside bold dark outlines.
 */
internal fun DrawScope.drawNeoPiece(type: PieceType, color: PieceColor, alpha: Float) {
    val c = neoColors(color, alpha)
    val outline = Stroke(width = 3.0f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val seam = Stroke(width = 2.1f, cap = StrokeCap.Round, join = StrokeJoin.Round)

    when (type) {
        PieceType.PAWN -> drawNeoPawn(c, outline, seam)
        PieceType.ROOK -> drawNeoRook(c, outline, seam)
        PieceType.KNIGHT -> drawNeoKnight(c, outline, seam)
        PieceType.BISHOP -> drawNeoBishop(c, outline, seam)
        PieceType.QUEEN -> drawNeoQueen(c, outline, seam)
        PieceType.KING -> drawNeoKing(c, outline, seam)
    }
}

private fun DrawScope.drawNeoBase(
    c: NeoColors,
    outline: Stroke,
    seam: Stroke,
    left: Float,
    right: Float,
    top: Float = 78.5f,
    bottom: Float = 88.5f
) {
    val base = Path().apply {
        moveTo(left + 2.5f, bottom)
        lineTo(right - 2.5f, bottom)
        cubicTo(right, bottom, right, bottom - 2.2f, right, bottom - 4.2f)
        cubicTo(right, top + 1.2f, right - 2.2f, top, right - 5.2f, top)
        lineTo(left + 5.2f, top)
        cubicTo(left + 2.2f, top, left, top + 1.2f, left, bottom - 4.2f)
        cubicTo(left, bottom - 2.2f, left, bottom, left + 2.5f, bottom)
        close()
    }
    drawPath(base, color = c.base, style = Fill)
    clipPath(base) {
        drawRect(
            color = c.shade,
            topLeft = Offset(right - 14f, top - 1f),
            size = Size(16f, bottom - top + 2f)
        )
        drawLine(
            color = c.bevel,
            start = Offset(left + 4f, top + 2.0f),
            end = Offset(right - 4f, top + 2.0f),
            strokeWidth = 1.6f,
            cap = StrokeCap.Round
        )
    }
    drawPath(base, color = c.outline, style = outline)
    // Subtle dark base separator line
    drawLine(
        color = c.seam.copy(alpha = 0.25f * c.seam.alpha),
        start = Offset(left + 4f, bottom - 2.6f),
        end = Offset(right - 4f, bottom - 2.6f),
        strokeWidth = seam.width * 0.55f,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawNeoPawn(c: NeoColors, outline: Stroke, seam: Stroke) {
    // Unified classic chubby Neo pawn silhouette
    val skirt = Path().apply {
        moveTo(25f, 88.5f)
        lineTo(75f, 88.5f)
        cubicTo(77f, 88.5f, 77f, 85.8f, 76.2f, 83.2f)
        cubicTo(73.2f, 73.5f, 62.5f, 67.5f, 59.8f, 57.5f)
        cubicTo(59.0f, 54.8f, 59.5f, 51.8f, 60.8f, 50.2f)
        lineTo(39.2f, 50.2f)
        cubicTo(40.5f, 51.8f, 41.0f, 54.8f, 40.2f, 57.5f)
        cubicTo(37.5f, 67.5f, 26.8f, 73.5f, 23.8f, 83.2f)
        cubicTo(23f, 85.8f, 23f, 88.5f, 25f, 88.5f)
        close()
    }
    val collar = Path().apply {
        addRoundRect(
            RoundRect(
                rect = Rect(37.5f, 44.5f, 62.5f, 51.8f),
                cornerRadius = CornerRadius(3.8f, 3.8f)
            )
        )
    }
    val head = Path().apply {
        addOval(Rect(center = Offset(50f, 33.8f), radius = 12.6f))
    }

    val combined = Path.combine(
        PathOperation.Union,
        Path.combine(PathOperation.Union, skirt, collar),
        head
    )

    drawPath(combined, color = c.base, style = Fill)
    clipPath(combined) {
        // Right-side curved cel-shading strip
        val shade = Path().apply {
            moveTo(52f, 18f)
            cubicTo(59f, 24f, 59.5f, 38f, 54f, 44.5f)
            cubicTo(57.5f, 47f, 57f, 51f, 54.5f, 52.5f)
            cubicTo(54.5f, 65f, 64f, 74f, 66.5f, 89f)
            lineTo(84f, 89f)
            lineTo(84f, 18f)
            close()
        }
        drawPath(shade, color = c.shade, style = Fill)

        // Subtle left highlight bevel on head
        drawArc(
            color = c.highlight,
            startAngle = 195f,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(40.5f, 24.3f),
            size = Size(19f, 19f),
            style = Stroke(width = 2.0f, cap = StrokeCap.Round)
        )
    }
    drawPath(combined, color = c.outline, style = outline)
    // Minimal subtle collar crease
    drawLine(
        color = c.seam.copy(alpha = 0.45f * c.seam.alpha),
        start = Offset(41.5f, 50.8f),
        end = Offset(58.5f, 50.8f),
        strokeWidth = seam.width * 0.7f,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawNeoRook(c: NeoColors, outline: Stroke, seam: Stroke) {
    // Upper battlement + shaft + curved plinth
    val body = Path().apply {
        moveTo(24.5f, 79f)
        cubicTo(24.8f, 75f, 27.5f, 72.5f, 30.8f, 71.5f)
        lineTo(33.2f, 40.5f)
        lineTo(27.0f, 35.8f)
        lineTo(27.0f, 19.5f)
        cubicTo(27.0f, 18.2f, 28.0f, 17.2f, 29.4f, 17.2f)
        lineTo(36.2f, 17.2f)
        cubicTo(37.4f, 17.2f, 38.2f, 18.0f, 38.2f, 19.2f)
        lineTo(38.2f, 26.2f)
        lineTo(44.2f, 26.2f)
        lineTo(44.2f, 19.2f)
        cubicTo(44.2f, 18.0f, 45.0f, 17.2f, 46.2f, 17.2f)
        lineTo(53.8f, 17.2f)
        cubicTo(55.0f, 17.2f, 55.8f, 18.0f, 55.8f, 19.2f)
        lineTo(55.8f, 26.2f)
        lineTo(61.8f, 26.2f)
        lineTo(61.8f, 19.2f)
        cubicTo(61.8f, 18.0f, 62.6f, 17.2f, 63.8f, 17.2f)
        lineTo(70.6f, 17.2f)
        cubicTo(72.0f, 17.2f, 73.0f, 18.2f, 73.0f, 19.5f)
        lineTo(73.0f, 35.8f)
        lineTo(66.8f, 40.5f)
        lineTo(69.2f, 71.5f)
        cubicTo(72.5f, 72.5f, 75.2f, 75f, 75.5f, 79f)
        close()
    }

    drawPath(body, color = c.base, style = Fill)
    clipPath(body) {
        // Right-side cel-shade across right merlon, tower, and plinth
        val shade = Path().apply {
            moveTo(60.5f, 15f)
            lineTo(76f, 15f)
            lineTo(78f, 81f)
            lineTo(61.5f, 81f)
            lineTo(59.5f, 40.5f)
            lineTo(62.5f, 35.8f)
            close()
        }
        drawPath(shade, color = c.shade, style = Fill)

        // Subtle dark shading band beneath crown overhang
        drawRect(
            color = c.shade,
            topLeft = Offset(30f, 40.2f),
            size = Size(40f, 3.0f)
        )
        // Subtle light bevel inside left edge
        drawLine(
            color = c.bevel,
            start = Offset(30.0f, 20.5f),
            end = Offset(30.0f, 34.5f),
            strokeWidth = 1.6f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = c.bevel,
            start = Offset(28.5f, 74.2f),
            end = Offset(71.5f, 74.2f),
            strokeWidth = 1.4f,
            cap = StrokeCap.Round
        )
    }
    drawPath(body, color = c.outline, style = outline)

    // Clean horizontal Neo seams
    drawLine(c.seam, Offset(28.5f, 35.8f), Offset(71.5f, 35.8f), strokeWidth = seam.width, cap = StrokeCap.Round)
    drawLine(c.seam, Offset(33.2f, 40.8f), Offset(66.8f, 40.8f), strokeWidth = seam.width * 0.9f, cap = StrokeCap.Round)
    drawLine(c.seam, Offset(30.5f, 72.0f), Offset(69.5f, 72.0f), strokeWidth = seam.width, cap = StrokeCap.Round)

    drawNeoBase(c, outline, seam, left = 19.5f, right = 80.5f)
}

private fun DrawScope.drawNeoKnight(c: NeoColors, outline: Stroke, seam: Stroke) {
    val horse = Path().apply {
        moveTo(26.5f, 79f)
        // Graceful concave chest rising to throat/chin
        cubicTo(26.8f, 64f, 38.5f, 54f, 44.5f, 44.8f)
        // Jawline and subtle chin tuck toward muzzle
        cubicTo(39.0f, 47.0f, 32.5f, 53.0f, 26.2f, 52.8f)
        cubicTo(22.2f, 52.6f, 18.6f, 49.5f, 18.4f, 45.2f)
        cubicTo(18.2f, 41.2f, 21.0f, 37.8f, 24.5f, 33.8f)
        // Forehead & bridge of nose
        cubicTo(29.0f, 28.6f, 33.8f, 23.8f, 37.8f, 20.6f)
        // Sharp pointed ear
        lineTo(39.6f, 11.8f)
        cubicTo(40.0f, 10.6f, 41.4f, 10.2f, 42.4f, 11.0f)
        lineTo(49.2f, 17.2f)
        // Broad arching Neo mane down the right back
        cubicTo(61.5f, 17.0f, 73.5f, 25.0f, 78.2f, 39.5f)
        cubicTo(82.0f, 51.5f, 80.2f, 66.5f, 75.5f, 79f)
        close()
    }

    drawPath(horse, color = c.base, style = Fill)
    clipPath(horse) {
        // Bold sweeping right-side mane & back cel-shade
        val maneShade = Path().apply {
            moveTo(49f, 15f)
            cubicTo(60f, 19f, 67.5f, 30f, 69.5f, 44f)
            cubicTo(71.5f, 56f, 68.5f, 68f, 64.5f, 80f)
            lineTo(84f, 80f)
            lineTo(84f, 15f)
            close()
        }
        drawPath(maneShade, color = c.shade, style = Fill)

        // Subtle throat shadow under jaw
        val jawShade = Path().apply {
            moveTo(44.5f, 44.8f)
            cubicTo(47.5f, 48.5f, 48.5f, 54.5f, 45.0f, 61.0f)
            cubicTo(41.0f, 68.0f, 33.0f, 73.5f, 30.0f, 79.5f)
            lineTo(25f, 79.5f)
            cubicTo(26f, 64f, 38f, 54f, 44.5f, 44.8f)
            close()
        }
        drawPath(jawShade, color = c.shade.copy(alpha = 0.55f * c.shade.alpha), style = Fill)
    }
    drawPath(horse, color = c.outline, style = outline)

    // Sleek slanted Neo eye
    rotate(degrees = -22f, pivot = Offset(36.8f, 31.2f)) {
        drawOval(
            color = c.seam,
            topLeft = Offset(33.4f, 29.3f),
            size = Size(6.8f, 3.8f)
        )
    }
    // Small nostril dot
    drawCircle(color = c.seam, radius = 1.9f, center = Offset(23.8f, 45.6f))
    // Subtle cheek/jaw crease
    val jawLine = Path().apply {
        moveTo(43.8f, 45.2f)
        cubicTo(48.0f, 42.6f, 51.0f, 38.8f, 51.6f, 34.4f)
    }
    drawPath(jawLine, color = c.seam, style = Stroke(width = seam.width * 0.9f, cap = StrokeCap.Round))

    drawNeoBase(c, outline, seam, left = 20.5f, right = 79.5f)
}

private fun DrawScope.drawNeoBishop(c: NeoColors, outline: Stroke, seam: Stroke) {
    // Sleek Neo bishop mitre with the signature diagonal cutout carved right into the silhouette
    val mitre = Path().apply {
        moveTo(31.5f, 72.5f)
        cubicTo(32.5f, 65.5f, 34.5f, 62.0f, 34.0f, 57.5f)
        cubicTo(27.0f, 49.5f, 27.2f, 35.0f, 38.0f, 24.5f)
        cubicTo(42.2f, 20.4f, 46.2f, 18.8f, 50.0f, 18.8f)
        cubicTo(53.4f, 18.8f, 56.6f, 20.0f, 59.8f, 22.8f)
        // Diagonal cutout diving inward toward center-left
        lineTo(47.8f, 35.8f)
        cubicTo(46.2f, 37.5f, 46.4f, 39.8f, 48.0f, 41.2f)
        cubicTo(49.6f, 42.6f, 51.8f, 42.5f, 53.4f, 40.8f)
        lineTo(65.2f, 28.0f)
        // Lower-right bulging mitre cheek
        cubicTo(72.6f, 36.8f, 72.5f, 50.0f, 66.0f, 57.5f)
        cubicTo(65.5f, 62.0f, 67.5f, 65.5f, 68.5f, 72.5f)
        // Slight flared plinth into base
        cubicTo(72.0f, 73.6f, 74.5f, 75.8f, 74.8f, 79.0f)
        lineTo(25.2f, 79.0f)
        cubicTo(25.5f, 75.8f, 28.0f, 73.6f, 31.5f, 72.5f)
        close()
    }
    val finial = Path().apply {
        addOval(Rect(center = Offset(50f, 14.5f), radius = 5.2f))
    }
    val combined = Path.combine(PathOperation.Union, mitre, finial)

    drawPath(combined, color = c.base, style = Fill)
    clipPath(combined) {
        val shade = Path().apply {
            moveTo(51.5f, 8f)
            cubicTo(56f, 12f, 56f, 18f, 52.5f, 20.5f)
            lineTo(64f, 24f)
            lineTo(74f, 30f)
            lineTo(74f, 80f)
            lineTo(59.5f, 80f)
            cubicTo(58.5f, 69f, 56.5f, 60f, 58.0f, 53f)
            cubicTo(61.5f, 45f, 62.5f, 36f, 59.0f, 29f)
            close()
        }
        drawPath(shade, color = c.shade, style = Fill)
        drawLine(
            color = c.bevel,
            start = Offset(29f, 75.0f),
            end = Offset(71f, 75.0f),
            strokeWidth = 1.4f,
            cap = StrokeCap.Round
        )
    }
    drawPath(combined, color = c.outline, style = outline)

    drawLine(c.seam, Offset(32.0f, 72.2f), Offset(68.0f, 72.2f), strokeWidth = seam.width, cap = StrokeCap.Round)
    drawLine(
        color = c.seam.copy(alpha = 0.55f * c.seam.alpha),
        start = Offset(34.5f, 58.0f),
        end = Offset(65.5f, 58.0f),
        strokeWidth = seam.width * 0.75f,
        cap = StrokeCap.Round
    )

    drawNeoBase(c, outline, seam, left = 20.5f, right = 79.5f)
}

private fun DrawScope.drawNeoQueen(c: NeoColors, outline: Stroke, seam: Stroke) {
    val crown = Path().apply {
        moveTo(27.0f, 72.2f)
        lineTo(14.0f, 33.8f)
        quadraticTo(24.0f, 50.0f, 28.0f, 51.0f)
        quadraticTo(30.8f, 51.6f, 31.5f, 46.5f)
        lineTo(31.2f, 25.0f)
        quadraticTo(39.0f, 43.0f, 42.6f, 45.2f)
        quadraticTo(45.2f, 46.6f, 46.5f, 42.5f)
        lineTo(50.0f, 21.2f)
        lineTo(53.5f, 42.5f)
        quadraticTo(54.8f, 46.6f, 57.4f, 45.2f)
        quadraticTo(61.0f, 43.0f, 68.8f, 25.0f)
        lineTo(68.5f, 46.5f)
        quadraticTo(69.2f, 51.6f, 72.0f, 51.0f)
        quadraticTo(76.0f, 50.0f, 86.0f, 33.8f)
        lineTo(73.0f, 72.2f)
        cubicTo(75.5f, 73.8f, 76.6f, 76.2f, 76.6f, 79.0f)
        lineTo(23.4f, 79.0f)
        cubicTo(23.4f, 76.2f, 24.5f, 73.8f, 27.0f, 72.2f)
        close()
    }
    val tips = listOf(
        Offset(13.2f, 30.8f),
        Offset(31.0f, 22.0f),
        Offset(50.0f, 17.8f),
        Offset(69.0f, 22.0f),
        Offset(86.8f, 30.8f)
    )
    var combined = crown
    for (t in tips) {
        val orb = Path().apply { addOval(Rect(center = t, radius = 4.6f)) }
        combined = Path.combine(PathOperation.Union, combined, orb)
    }

    drawPath(combined, color = c.base, style = Fill)
    clipPath(combined) {
        val shade = Path().apply {
            moveTo(64f, 14f)
            lineTo(94f, 14f)
            lineTo(94f, 81f)
            lineTo(62.5f, 81f)
            lineTo(67.5f, 56f)
            lineTo(73.5f, 42f)
            close()
        }
        drawPath(shade, color = c.shade, style = Fill)
        // Subtle shade along right side of middle-right spire
        val midShade = Path().apply {
            moveTo(50.5f, 12f)
            lineTo(56f, 12f)
            lineTo(58f, 50f)
            lineTo(52.5f, 50f)
            close()
        }
        drawPath(midShade, color = c.shade.copy(alpha = 0.55f * c.shade.alpha), style = Fill)
    }
    drawPath(combined, color = c.outline, style = outline)

    drawLine(c.seam, Offset(27.0f, 72.2f), Offset(73.0f, 72.2f), strokeWidth = seam.width, cap = StrokeCap.Round)
    drawLine(
        color = c.seam.copy(alpha = 0.45f * c.seam.alpha),
        start = Offset(29.0f, 65.5f),
        end = Offset(71.0f, 65.5f),
        strokeWidth = seam.width * 0.7f,
        cap = StrokeCap.Round
    )

    drawNeoBase(c, outline, seam, left = 21.0f, right = 79.0f)
}

private fun DrawScope.drawNeoKing(c: NeoColors, outline: Stroke, seam: Stroke) {
    // Unified chunky Greek cross (no internal overlapping lines)
    val cross = Path().apply {
        moveTo(45.5f, 10.5f)
        lineTo(54.5f, 10.5f)
        lineTo(54.5f, 15.8f)
        lineTo(60.2f, 15.8f)
        lineTo(60.2f, 23.0f)
        lineTo(54.5f, 23.0f)
        lineTo(54.5f, 29.0f)
        lineTo(45.5f, 29.0f)
        lineTo(45.5f, 23.0f)
        lineTo(39.8f, 23.0f)
        lineTo(39.8f, 15.8f)
        lineTo(45.5f, 15.8f)
        close()
    }
    // Wide heart-shaped Neo crown lobes + lower plinth
    val lobes = Path().apply {
        moveTo(26.8f, 72.0f)
        cubicTo(15.5f, 60.5f, 11.8f, 44.0f, 19.2f, 34.8f)
        cubicTo(25.2f, 27.5f, 38.0f, 28.2f, 45.2f, 36.2f)
        // Small central arch rise
        cubicTo(46.8f, 31.0f, 48.2f, 28.0f, 50.0f, 28.0f)
        cubicTo(51.8f, 28.0f, 53.2f, 31.0f, 54.8f, 36.2f)
        cubicTo(62.0f, 28.2f, 74.8f, 27.5f, 80.8f, 34.8f)
        cubicTo(88.2f, 44.0f, 84.5f, 60.5f, 73.2f, 72.0f)
        cubicTo(75.8f, 73.6f, 76.8f, 76.2f, 76.8f, 79.0f)
        lineTo(23.2f, 79.0f)
        cubicTo(23.2f, 76.2f, 24.2f, 73.6f, 26.8f, 72.0f)
        close()
    }
    val combined = Path.combine(PathOperation.Union, lobes, cross)

    drawPath(combined, color = c.base, style = Fill)
    clipPath(combined) {
        // Right-side cel-shade hugging the right lobe and right side of cross
        val shade = Path().apply {
            moveTo(50.5f, 9f)
            lineTo(62f, 9f)
            lineTo(62f, 29f)
            lineTo(90f, 29f)
            lineTo(90f, 81f)
            lineTo(61.5f, 81f)
            cubicTo(71.5f, 68f, 76.5f, 52f, 70.5f, 39f)
            cubicTo(66.5f, 32f, 58f, 32f, 52.5f, 36f)
            lineTo(51.5f, 28f)
            close()
        }
        drawPath(shade, color = c.shade, style = Fill)
    }
    drawPath(combined, color = c.outline, style = outline)

    // Signature recessed inner lobe arches (as seen in the screenshot)
    val leftArch = Path().apply {
        moveTo(41.5f, 58.0f)
        cubicTo(40.5f, 46.5f, 34.8f, 40.5f, 28.5f, 43.0f)
        cubicTo(23.5f, 45.0f, 23.8f, 53.0f, 30.2f, 58.5f)
    }
    val rightArch = Path().apply {
        moveTo(58.5f, 58.0f)
        cubicTo(59.5f, 46.5f, 65.2f, 40.5f, 71.5f, 43.0f)
        cubicTo(76.5f, 45.0f, 76.2f, 53.0f, 69.8f, 58.5f)
    }
    val innerStroke = Stroke(width = seam.width * 0.95f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawPath(leftArch, color = c.seam, style = innerStroke)
    drawPath(rightArch, color = c.seam, style = innerStroke)

    // Subtle center spine and base collar seams
    drawLine(c.seam, Offset(50.0f, 34.5f), Offset(50.0f, 58.5f), strokeWidth = seam.width * 0.85f, cap = StrokeCap.Round)
    drawLine(c.seam, Offset(27.0f, 72.0f), Offset(73.0f, 72.0f), strokeWidth = seam.width, cap = StrokeCap.Round)
    drawLine(
        color = c.seam.copy(alpha = 0.45f * c.seam.alpha),
        start = Offset(28.5f, 64.5f),
        end = Offset(71.5f, 64.5f),
        strokeWidth = seam.width * 0.7f,
        cap = StrokeCap.Round
    )

    drawNeoBase(c, outline, seam, left = 21.0f, right = 79.0f)
}
