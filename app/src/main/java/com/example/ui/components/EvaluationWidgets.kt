package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.chess.EngineEvaluation
import com.example.chess.MoveClassification
import com.example.chess.Piece
import com.example.chess.PieceColor
import com.example.chess.PieceType
import com.example.ui.theme.EvalBlackFill
import com.example.ui.theme.EvalTextStyle
import com.example.ui.theme.EvalWhiteFill
import com.example.ui.theme.MoveBestColor
import com.example.ui.theme.MoveBlunderColor
import com.example.ui.theme.MoveBookColor
import com.example.ui.theme.MoveGoodColor
import com.example.ui.theme.MoveInaccuracyColor
import com.example.ui.theme.MoveMistakeColor
import com.example.ui.theme.PieceSetStyle

@Composable
fun EvaluationBar(
    evaluation: EngineEvaluation,
    flipped: Boolean,
    modifier: Modifier = Modifier
) {
    val whiteFraction by animateFloatAsState(
        targetValue = evaluation.whiteGaugeFraction(),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "eval_bar"
    )
    val whiteAdvantage = evaluation.effectiveCp() >= 0
    val scoreText = evaluation.formatScore()
    val shape = RoundedCornerShape(4.dp)

    Box(
        modifier = modifier
            .width(20.dp)
            .clip(shape)
            .background(EvalBlackFill)
            .border(1.dp, Color(0xFF1F1D1B), shape)
            .testTag("evaluation_bar")
            .semantics(mergeDescendants = true) {
                contentDescription = "Evaluation: $scoreText"
            }
    ) {
        // White fill anchored at bottom normally, or top when flipped
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(whiteFraction)
                .align(if (flipped) Alignment.TopCenter else Alignment.BottomCenter)
                .background(EvalWhiteFill)
        )
        val labelAtBottom = (whiteAdvantage && !flipped) || (!whiteAdvantage && flipped)
        val labelColor = if (whiteAdvantage) Color(0xFF262421) else Color(0xFFF8F8F7)
        Text(
            text = scoreText.replace("+", ""),
            style = EvalTextStyle.copy(fontSize = 8.sp, lineHeight = 10.sp),
            color = labelColor,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .align(if (labelAtBottom) Alignment.BottomCenter else Alignment.TopCenter)
                .padding(vertical = 4.dp, horizontal = 1.dp)
        )
    }
}

@Composable
fun EvaluationGraph(
    evalsCp: List<Int>,
    activePly: Int,
    onSelectPly: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val midColor = MaterialTheme.colorScheme.outlineVariant
    val bgColor = MaterialTheme.colorScheme.surfaceContainerLow
    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(132.dp)
            .clip(shape)
            .background(bgColor)
            .border(1.dp, midColor, shape)
            .pointerInput(evalsCp.size) {
                detectTapGestures { offset ->
                    if (evalsCp.isEmpty()) return@detectTapGestures
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val ply = (frac * (evalsCp.size - 1)).toInt().coerceIn(0, evalsCp.lastIndex)
                    onSelectPly(ply)
                }
            }
            .testTag("eval_graph")
    ) {
        if (evalsCp.size < 2) {
            Text(
                text = "Run engine review to plot advantage swings",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center)
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize().padding(vertical = 8.dp)) {
                val w = size.width
                val h = size.height
                val midY = h / 2f
                val maxCp = 700f
                val stepX = w / (evalsCp.size - 1).coerceAtLeast(1)

                fun yFor(cp: Int): Float {
                    val clamped = cp.coerceIn(-maxCp.toInt(), maxCp.toInt()).toFloat()
                    return midY - (clamped / maxCp) * (h * 0.46f)
                }

                // Fill areas
                val whiteArea = Path().apply {
                    moveTo(0f, midY)
                    evalsCp.forEachIndexed { i, cp ->
                        lineTo(i * stepX, minOf(midY, yFor(cp)))
                    }
                    lineTo(w, midY)
                    close()
                }
                drawPath(whiteArea, color = EvalWhiteFill.copy(alpha = 0.85f))

                val blackArea = Path().apply {
                    moveTo(0f, midY)
                    evalsCp.forEachIndexed { i, cp ->
                        lineTo(i * stepX, maxOf(midY, yFor(cp)))
                    }
                    lineTo(w, midY)
                    close()
                }
                drawPath(blackArea, color = Color(0xFF3E4440).copy(alpha = 0.72f))

                // Midline
                drawLine(midColor, Offset(0f, midY), Offset(w, midY), strokeWidth = 1.5f)

                // Eval stroke
                val curve = Path().apply {
                    evalsCp.forEachIndexed { i, cp ->
                        val x = i * stepX
                        val y = yFor(cp)
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                }
                drawPath(curve, color = lineColor, style = Stroke(width = 2.5f))

                // Active ply marker
                val clampedPly = activePly.coerceIn(0, evalsCp.lastIndex)
                val markerX = clampedPly * stepX
                val markerY = yFor(evalsCp[clampedPly])
                drawLine(lineColor, Offset(markerX, 0f), Offset(markerX, h), strokeWidth = 2f)
                drawCircle(lineColor, radius = 5.dp.toPx(), center = Offset(markerX, markerY))
                drawCircle(Color.White, radius = 2.dp.toPx(), center = Offset(markerX, markerY))
            }
        }
    }
}

fun classificationColor(c: MoveClassification): Color = when (c) {
    MoveClassification.BOOK -> MoveBookColor
    MoveClassification.BEST -> MoveBestColor
    MoveClassification.GOOD -> MoveGoodColor
    MoveClassification.INACCURACY -> MoveInaccuracyColor
    MoveClassification.MISTAKE -> MoveMistakeColor
    MoveClassification.BLUNDER -> MoveBlunderColor
}

@Composable
fun OpeningStatsBar(
    whitePct: Int,
    drawPct: Int,
    blackPct: Int,
    modifier: Modifier = Modifier
) {
    val total = (whitePct + drawPct + blackPct).coerceAtLeast(1).toFloat()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp))
    ) {
        if (whitePct > 0) {
            Box(
                Modifier
                    .weight(whitePct / total)
                    .fillMaxHeight()
                    .background(Color(0xFFEAE5D9))
            )
        }
        if (drawPct > 0) {
            Box(
                Modifier
                    .weight(drawPct / total)
                    .fillMaxHeight()
                    .background(Color(0xFF7D827C))
            )
        }
        if (blackPct > 0) {
            Box(
                Modifier
                    .weight(blackPct / total)
                    .fillMaxHeight()
                    .background(Color(0xFF2B2E2C))
            )
        }
    }
}

@Composable
fun CapturedPiecesStrip(
    capturedTypes: List<PieceType>,
    capturedColor: PieceColor,
    materialAdvantage: Int,
    pieceSet: PieceSetStyle,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy((-2).dp)
    ) {
        val visible = capturedTypes.take(10)
        for (type in visible) {
            ChessPieceIcon(
                piece = Piece(capturedColor, type),
                style = pieceSet,
                modifier = Modifier.size(16.dp)
            )
        }
        if (materialAdvantage > 0) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = "+$materialAdvantage",
                style = EvalTextStyle,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
fun PromotionPickerDialog(
    color: PieceColor,
    pieceSet: PieceSetStyle,
    onSelect: (PieceType) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.action_promote_title),
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                for (type in PieceType.promotionChoices) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelect(type) }
                            .testTag("promote_${type.name.lowercase()}")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            ChessPieceIcon(
                                piece = Piece(color, type),
                                style = pieceSet,
                                modifier = Modifier.size(44.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), fontWeight = FontWeight.Medium)
            }
        }
    )
}
