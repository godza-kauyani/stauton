package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.chess.ChessMove
import com.example.chess.ChessPosition
import com.example.chess.PieceColor
import com.example.chess.Squares
import com.example.ui.theme.BoardThemeSpec
import com.example.ui.theme.PieceSetStyle
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class BoardArrow(
    val from: Int,
    val to: Int,
    val color: Color
)

@Composable
fun ChessBoardView(
    position: ChessPosition,
    boardTheme: BoardThemeSpec,
    pieceSet: PieceSetStyle,
    modifier: Modifier = Modifier,
    flipped: Boolean = false,
    interactive: Boolean = true,
    showCoordinates: Boolean = true,
    showLegalMoves: Boolean = true,
    lastMove: Pair<Int, Int>? = null,
    selectedSquare: Int? = null,
    legalTargets: List<ChessMove> = emptyList(),
    hintSquare: Int? = null,
    markedSquares: Set<Int> = emptySet(),
    arrows: List<BoardArrow> = emptyList(),
    onSquareTap: (Int) -> Unit = {},
    onDragMove: (from: Int, to: Int) -> Unit = { _, _ -> },
    onDragStartSquare: (Int) -> Unit = {},
    onToggleMarkSquare: ((Int) -> Unit)? = null
) {
    val currentPos by rememberUpdatedState(position)
    val currentFlipped by rememberUpdatedState(flipped)
    val currentInteractive by rememberUpdatedState(interactive)
    val currentOnTap by rememberUpdatedState(onSquareTap)
    val currentOnDragMove by rememberUpdatedState(onDragMove)
    val currentOnDragStart by rememberUpdatedState(onDragStartSquare)
    val currentOnToggleMark by rememberUpdatedState(onToggleMarkSquare)
    val haptics by rememberUpdatedState(LocalHapticFeedback.current)

    var draggingFrom by remember { mutableStateOf<Int?>(null) }
    var dragOffset by remember { mutableStateOf<Offset?>(null) }
    var hoverSquare by remember { mutableStateOf<Int?>(null) }
    var localMarkedSquares by remember { mutableStateOf<Set<Int>>(emptySet()) }

    // Clear ad-hoc user red square highlights when a new move updates the position
    val posKey = remember(position) { position.toFen() }
    LaunchedEffect(posKey) {
        if (localMarkedSquares.isNotEmpty()) {
            localMarkedSquares = emptySet()
        }
    }

    val allMarked = if (markedSquares.isEmpty()) localMarkedSquares else markedSquares + localMarkedSquares

    val coordPaintLeft = remember {
        Paint().apply {
            isAntiAlias = true
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
    }
    val coordPaintRight = remember {
        Paint().apply {
            isAntiAlias = true
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
    }

    val neoBitmaps = if (pieceSet == PieceSetStyle.NEO) rememberNeoPieceBitmaps() else null

    val outerShape = RoundedCornerShape(3.dp)
    val innerShape = RoundedCornerShape(1.5.dp)
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(outerShape)
            .background(boardTheme.frameColor)
            .padding(1.5.dp)
            .clip(innerShape)
            .testTag("chess_board")
            .semantics {
                contentDescription = "Interactive chessboard, ${if (position.sideToMove == PieceColor.WHITE) "White" else "Black"} to move"
            }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    val longPressMs = viewConfiguration.longPressTimeoutMillis
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!currentInteractive && currentOnToggleMark == null) return@awaitEachGesture
                        val sqSize = minOf(size.width, size.height) / 8f
                        if (sqSize <= 0f) return@awaitEachGesture

                        val startSq = offsetToSquare(down.position, sqSize, currentFlipped)
                        val startPos = down.position
                        val downTime = down.uptimeMillis
                        var movedFar = false
                        var longPressed = false
                        val startPiece = if (startSq != null) currentPos.pieceAt(startSq) else null
                        val canDrag = currentInteractive && startPiece != null && startPiece.color == currentPos.sideToMove

                        while (true) {
                            val remaining = if (!movedFar && !longPressed && startSq != null) {
                                (longPressMs - (currentEvent.changes.firstOrNull()?.uptimeMillis?.minus(downTime) ?: 0L)).coerceAtLeast(16L)
                            } else {
                                Long.MAX_VALUE
                            }
                            val event = if (remaining < Long.MAX_VALUE) {
                                withTimeoutOrNull(remaining) { awaitPointerEvent() }
                            } else {
                                awaitPointerEvent()
                            }

                            if (event == null) {
                                // Long press fired without movement -> toggle crisp red square annotation
                                if (!movedFar && !longPressed && startSq != null) {
                                    longPressed = true
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val callback = currentOnToggleMark
                                    if (callback != null) {
                                        callback(startSq)
                                    } else {
                                        localMarkedSquares = if (startSq in localMarkedSquares) {
                                            localMarkedSquares - startSq
                                        } else {
                                            localMarkedSquares + startSq
                                        }
                                    }
                                }
                                continue
                            }

                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed && !movedFar) break
                            if (!change.pressed) {
                                if (movedFar && draggingFrom != null) {
                                    val dropSq = offsetToSquare(change.position, sqSize, currentFlipped)
                                    val fromSq = draggingFrom!!
                                    draggingFrom = null
                                    dragOffset = null
                                    hoverSquare = null
                                    if (dropSq != null && dropSq != fromSq) {
                                        currentOnDragMove(fromSq, dropSq)
                                    }
                                } else if (!longPressed && !movedFar && startSq != null && currentInteractive) {
                                    draggingFrom = null
                                    dragOffset = null
                                    hoverSquare = null
                                    if (localMarkedSquares.isNotEmpty()) {
                                        localMarkedSquares = emptySet()
                                    }
                                    currentOnTap(startSq)
                                }
                                break
                            }
                            if (!longPressed && change.positionChanged()) {
                                val dist = hypot(change.position.x - startPos.x, change.position.y - startPos.y)
                                if (!movedFar && dist > sqSize * 0.18f) {
                                    movedFar = true
                                    if (canDrag) {
                                        draggingFrom = startSq
                                        if (startSq != null) currentOnDragStart(startSq)
                                    }
                                }
                                if (movedFar && canDrag) {
                                    dragOffset = change.position
                                    hoverSquare = offsetToSquare(change.position, sqSize, currentFlipped)
                                    change.consume()
                                }
                            }
                        }
                    }
                }
        ) {
            val boardSide = minOf(size.width, size.height)
            val sqSize = boardSide / 8f
            val checkedKingSq = if (position.isInCheck()) position.findKing(position.sideToMove) else -1
            val legalByTarget = legalTargets.associateBy { it.to }

            // 1. Crisp flat squares & highlights
            for (rank in 0..7) {
                for (file in 0..7) {
                    val sq = Squares.of(file, rank)
                    val topLeft = squareToTopLeft(sq, sqSize, flipped)
                    val isLight = Squares.isLight(sq)
                    val isRedMarked = sq in allMarked || sq == checkedKingSq
                    val baseColor = when {
                        isRedMarked -> if (isLight) boardTheme.markedRedLight else boardTheme.markedRedDark
                        isLight -> boardTheme.lightSquare
                        else -> boardTheme.darkSquare
                    }
                    drawRect(
                        color = baseColor,
                        topLeft = topLeft,
                        size = Size(sqSize + 0.6f, sqSize + 0.6f)
                    )
                    if (!isRedMarked && lastMove != null && (sq == lastMove.first || sq == lastMove.second)) {
                        drawRect(boardTheme.lastMoveTint, topLeft, Size(sqSize + 0.4f, sqSize + 0.4f))
                    }
                    if (sq == selectedSquare || sq == draggingFrom) {
                        if (isRedMarked) {
                            drawRect(
                                color = Color(0xCCF6F669),
                                topLeft = topLeft + Offset(sqSize * 0.04f, sqSize * 0.04f),
                                size = Size(sqSize * 0.92f, sqSize * 0.92f),
                                style = Stroke(width = sqSize * 0.08f)
                            )
                        } else {
                            drawRect(boardTheme.selectedTint, topLeft, Size(sqSize + 0.4f, sqSize + 0.4f))
                        }
                    }
                    if (sq == hintSquare) {
                        drawRect(
                            color = Color(0xCCF7C631),
                            topLeft = topLeft + Offset(sqSize * 0.04f, sqSize * 0.04f),
                            size = Size(sqSize * 0.92f, sqSize * 0.92f),
                            style = Stroke(width = sqSize * 0.09f)
                        )
                    }
                    if (sq == hoverSquare && draggingFrom != null && sq != draggingFrom) {
                        drawRect(
                            color = Color.White.copy(alpha = 0.65f),
                            topLeft = topLeft + Offset(sqSize * 0.035f, sqSize * 0.035f),
                            size = Size(sqSize * 0.93f, sqSize * 0.93f),
                            style = Stroke(width = sqSize * 0.075f)
                        )
                    }
                }
            }

            // 2. Bold sans-serif corner coordinates (flush top-left & bottom-right)
            if (showCoordinates) {
                val textSizePx = sqSize * 0.232f
                coordPaintLeft.textSize = textSizePx
                coordPaintRight.textSize = textSizePx
                drawIntoCanvas { canvas ->
                    for (i in 0..7) {
                        // Left edge rank labels (8..1)
                        val rankBoard = if (flipped) 7 - i else i
                        val fileBoardLeft = if (flipped) 7 else 0
                        val sqLeft = Squares.of(fileBoardLeft, rankBoard)
                        coordPaintLeft.color = (if (Squares.isLight(sqLeft)) boardTheme.darkSquare else boardTheme.lightSquare).toArgb()
                        val rankLabel = ('8' - rankBoard).toString()
                        canvas.nativeCanvas.drawText(
                            rankLabel,
                            sqSize * 0.055f,
                            i * sqSize + sqSize * 0.235f,
                            coordPaintLeft
                        )

                        // Bottom edge file labels (a..h)
                        val fileBoard = if (flipped) 7 - i else i
                        val rankBoardBottom = if (flipped) 0 else 7
                        val sqBottom = Squares.of(fileBoard, rankBoardBottom)
                        coordPaintRight.color = (if (Squares.isLight(sqBottom)) boardTheme.darkSquare else boardTheme.lightSquare).toArgb()
                        val fileLabel = ('a' + fileBoard).toString()
                        canvas.nativeCanvas.drawText(
                            fileLabel,
                            (i + 1) * sqSize - sqSize * 0.055f,
                            boardSide - sqSize * 0.055f,
                            coordPaintRight
                        )
                    }
                }
            }

            // 3. Legal move hints
            if (showLegalMoves) {
                for ((targetSq, move) in legalByTarget) {
                    val topLeft = squareToTopLeft(targetSq, sqSize, flipped)
                    val center = Offset(topLeft.x + sqSize / 2f, topLeft.y + sqSize / 2f)
                    if (move.capture || move.enPassant) {
                        drawCircle(
                            color = Color(0x3D000000),
                            radius = sqSize * 0.43f,
                            center = center,
                            style = Stroke(width = sqSize * 0.095f)
                        )
                    } else {
                        drawCircle(
                            color = Color(0x38000000),
                            radius = sqSize * 0.165f,
                            center = center
                        )
                    }
                }
            }

            // 4. Pieces
            for (sq in 0..63) {
                if (sq == draggingFrom) continue
                val piece = position.board[sq] ?: continue
                drawChessPiece(
                    piece = piece,
                    style = pieceSet,
                    topLeft = squareToTopLeft(sq, sqSize, flipped),
                    squareSize = sqSize,
                    alpha = 1f,
                    neoBitmaps = neoBitmaps
                )
            }

            // 5. Arrows (engine best move / puzzle hint)
            for (arrow in arrows) {
                drawBoardArrow(arrow, sqSize, flipped)
            }

            // 6. Floating dragged piece
            val fromSq = draggingFrom
            val ptr = dragOffset
            if (fromSq != null && ptr != null) {
                val piece = position.board[fromSq]
                if (piece != null) {
                    val lifted = sqSize * 1.18f
                    drawChessPiece(
                        piece = piece,
                        style = pieceSet,
                        topLeft = Offset(ptr.x - lifted / 2f, ptr.y - lifted * 0.58f),
                        squareSize = lifted,
                        alpha = 0.96f,
                        neoBitmaps = neoBitmaps
                    )
                }
            }
        }
    }
}

private fun squareToTopLeft(sq: Int, sqSize: Float, flipped: Boolean): Offset {
    val file = Squares.fileOf(sq)
    val rank = Squares.rankOf(sq)
    val col = if (flipped) 7 - file else file
    val row = if (flipped) 7 - rank else rank
    return Offset(col * sqSize, row * sqSize)
}

private fun offsetToSquare(offset: Offset, sqSize: Float, flipped: Boolean): Int? {
    val col = (offset.x / sqSize).toInt()
    val row = (offset.y / sqSize).toInt()
    if (col !in 0..7 || row !in 0..7) return null
    val file = if (flipped) 7 - col else col
    val rank = if (flipped) 7 - row else row
    return Squares.of(file, rank)
}

private fun DrawScope.drawBoardArrow(arrow: BoardArrow, sqSize: Float, flipped: Boolean) {
    val startTl = squareToTopLeft(arrow.from, sqSize, flipped)
    val endTl = squareToTopLeft(arrow.to, sqSize, flipped)
    val start = Offset(startTl.x + sqSize / 2f, startTl.y + sqSize / 2f)
    val end = Offset(endTl.x + sqSize / 2f, endTl.y + sqSize / 2f)
    val dx = end.x - start.x
    val dy = end.y - start.y
    val dist = hypot(dx, dy)
    if (dist < 4f) return

    val angle = atan2(dy, dx)
    val headLen = sqSize * 0.42f
    val headWidth = sqSize * 0.36f
    val shaftWidth = sqSize * 0.16f
    val shaftStart = Offset(start.x + cos(angle) * sqSize * 0.14f, start.y + sin(angle) * sqSize * 0.14f)
    val shaftEnd = Offset(end.x - cos(angle) * headLen * 0.78f, end.y - sin(angle) * headLen * 0.78f)

    drawLine(
        color = arrow.color,
        start = shaftStart,
        end = shaftEnd,
        strokeWidth = shaftWidth,
        cap = StrokeCap.Round
    )

    val tip = end
    val left = Offset(
        end.x - cos(angle) * headLen - sin(angle) * headWidth / 2f,
        end.y - sin(angle) * headLen + cos(angle) * headWidth / 2f
    )
    val right = Offset(
        end.x - cos(angle) * headLen + sin(angle) * headWidth / 2f,
        end.y - sin(angle) * headLen - cos(angle) * headWidth / 2f
    )
    val head = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(left.x, left.y)
        lineTo(right.x, right.y)
        close()
    }
    drawPath(head, color = arrow.color)
}
