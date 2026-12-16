package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.chess.ChessMove
import com.example.chess.ChessPosition
import com.example.chess.ChessSound
import com.example.chess.PieceColor
import com.example.chess.PieceType
import com.example.chess.PuzzleLibrary
import com.example.chess.SoundPlayer
import com.example.chess.Squares
import com.example.ui.components.BoardArrow
import com.example.ui.components.ChessBoardView
import com.example.ui.components.PromotionPickerDialog
import com.example.ui.theme.BoardThemes
import com.example.ui.theme.EvalTextStyle
import com.example.ui.theme.HintArrowColor
import com.example.ui.theme.MoveBestColor
import com.example.ui.theme.MoveBlunderColor
import com.example.ui.theme.PieceSetStyle
import com.example.ui.viewmodel.AppSessionViewModel
import com.example.ui.viewmodel.PendingPromotion
import kotlinx.coroutines.delay

private enum class PuzzleFeedback {
    PROMPT,
    STEP_OK,
    WRONG,
    SOLVED,
    REVEALED
}

@Composable
fun PuzzlesScreen(
    sessionVm: AppSessionViewModel,
    onAnalyzeFen: (String) -> Unit
) {
    val profile by sessionVm.profile.collectAsStateWithLifecycle()
    var selectedTheme by remember { mutableStateOf("All") }
    val filtered = remember(selectedTheme) {
        if (selectedTheme == "All") PuzzleLibrary.puzzles
        else PuzzleLibrary.puzzles.filter { it.theme == selectedTheme }
    }
    var puzzleIndex by remember(selectedTheme) { mutableIntStateOf(0) }
    val puzzle = filtered.getOrElse(puzzleIndex) { PuzzleLibrary.puzzles.first() }

    var position by remember(puzzle.id) { mutableStateOf(ChessPosition.fromFen(puzzle.fen) ?: ChessPosition.initial()) }
    var stepIdx by remember(puzzle.id) { mutableIntStateOf(0) }
    var selectedSq by remember(puzzle.id) { mutableStateOf<Int?>(null) }
    var legalTargets by remember(puzzle.id) { mutableStateOf<List<ChessMove>>(emptyList()) }
    var lastMove by remember(puzzle.id) { mutableStateOf<Pair<Int, Int>?>(null) }
    var feedback by remember(puzzle.id) { mutableStateOf(PuzzleFeedback.PROMPT) }
    var hintLevel by remember(puzzle.id) { mutableIntStateOf(0) } // 0 none, 1 square+text, 2 arrow
    var ratedRecorded by remember(puzzle.id) { mutableStateOf(false) }
    var pendingReply by remember(puzzle.id) { mutableStateOf(false) }
    var pendingPromo by remember(puzzle.id) { mutableStateOf<PendingPromotion?>(null) }
    var showCatalog by remember { mutableStateOf(false) }

    val playerColor = remember(puzzle.id) {
        (ChessPosition.fromFen(puzzle.fen) ?: ChessPosition.initial()).sideToMove
    }
    val flipped = playerColor == PieceColor.BLACK

    val boardTheme = remember(profile.boardThemeId, profile.customLightHex, profile.customDarkHex, profile.customHighlightHex) {
        BoardThemes.resolve(
            profile.boardThemeId,
            profile.customLightHex ?: BoardThemes.DEFAULT_CUSTOM_LIGHT,
            profile.customDarkHex ?: BoardThemes.DEFAULT_CUSTOM_DARK,
            profile.customHighlightHex ?: BoardThemes.DEFAULT_CUSTOM_HIGHLIGHT
        )
    }
    val pieceSet = remember(profile.pieceSetId) { PieceSetStyle.fromId(profile.pieceSetId) }

    // Play opponent's automatic reply after player finds an intermediate step
    LaunchedEffect(puzzle.id, pendingReply, stepIdx) {
        if (pendingReply && stepIdx < puzzle.solutionUci.size) {
            delay(340)
            val replyUci = puzzle.solutionUci[stepIdx]
            val replyMove = position.parseUciMove(replyUci)
            if (replyMove != null) {
                position = position.makeMove(replyMove)
                lastMove = replyMove.from to replyMove.to
                stepIdx++
                SoundPlayer.play(if (replyMove.capture) ChessSound.CAPTURE else ChessSound.MOVE)
            }
            pendingReply = false
        }
    }

    fun resetPuzzle() {
        position = ChessPosition.fromFen(puzzle.fen) ?: ChessPosition.initial()
        stepIdx = 0
        selectedSq = null
        legalTargets = emptyList()
        lastMove = null
        feedback = PuzzleFeedback.PROMPT
        hintLevel = 0
        pendingReply = false
        pendingPromo = null
    }

    fun submitMove(move: ChessMove) {
        if (feedback == PuzzleFeedback.SOLVED || feedback == PuzzleFeedback.REVEALED || pendingReply) return
        val expectedUci = puzzle.solutionUci.getOrNull(stepIdx) ?: return
        val nextPos = position.makeMove(move)
        val isImmediateMate = nextPos.isInCheck() && nextPos.generateLegalMoves().isEmpty()
        val matchesExpected = move.toUci().equals(expectedUci, ignoreCase = true)

        if (matchesExpected || (puzzle.endsInCheckmate && isImmediateMate)) {
            position = nextPos
            lastMove = move.from to move.to
            selectedSq = null
            legalTargets = emptyList()
            hintLevel = 0
            val nextStep = stepIdx + 1
            if (nextStep >= puzzle.solutionUci.size || (puzzle.endsInCheckmate && isImmediateMate)) {
                stepIdx = puzzle.solutionUci.size
                feedback = PuzzleFeedback.SOLVED
                SoundPlayer.play(ChessSound.SUCCESS)
                sessionVm.recordPuzzleOutcome(puzzle.id, puzzle.rating, solved = true, alreadyAttempted = ratedRecorded)
                ratedRecorded = true
            } else {
                stepIdx = nextStep
                feedback = PuzzleFeedback.STEP_OK
                SoundPlayer.play(if (move.capture) ChessSound.CAPTURE else ChessSound.MOVE)
                pendingReply = true
            }
        } else {
            selectedSq = null
            legalTargets = emptyList()
            feedback = PuzzleFeedback.WRONG
            SoundPlayer.play(ChessSound.ERROR)
            sessionVm.recordPuzzleOutcome(puzzle.id, puzzle.rating, solved = false, alreadyAttempted = ratedRecorded)
            ratedRecorded = true
        }
    }

    fun tryPair(from: Int, to: Int) {
        val matching = position.generateLegalMoves(from).filter { it.to == to }
        if (matching.isEmpty()) {
            selectedSq = null
            legalTargets = emptyList()
            return
        }
        if (matching.size > 1 && matching.any { it.promotion != null }) {
            pendingPromo = PendingPromotion(from, to, position.sideToMove)
        } else {
            submitMove(matching[0])
        }
    }

    val expectedUci = puzzle.solutionUci.getOrNull(stepIdx)
    val hintSquare = if (hintLevel >= 1 && expectedUci != null && expectedUci.length >= 2) {
        Squares.fromAlgebraic(expectedUci.substring(0, 2))
    } else null
    val arrows = remember(hintLevel, expectedUci) {
        if (hintLevel >= 2 && expectedUci != null && expectedUci.length >= 4) {
            val f = Squares.fromAlgebraic(expectedUci.substring(0, 2))
            val t = Squares.fromAlgebraic(expectedUci.substring(2, 4))
            if (f != null && t != null) listOf(BoardArrow(f, t, HintArrowColor)) else emptyList()
        } else emptyList()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header + Stats Banner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.puzzles_title),
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { showCatalog = true },
                modifier = Modifier.testTag("puzzle_catalog_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, contentDescription = "Browse all puzzles")
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(horizontal = 14.dp, vertical = 4.dp)
                .height(92.dp)
                .clip(RoundedCornerShape(18.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_puzzle_banner_1797410213326),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0.0f to Color(0xEE111914),
                            0.62f to Color(0xCC111914),
                            1.0f to Color(0x44111914)
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                StatBlock(
                    label = stringResource(R.string.puzzles_rating),
                    value = profile.puzzleRating.toString(),
                    highlight = true
                )
                StatBlock(
                    label = stringResource(R.string.puzzles_streak),
                    value = "${profile.puzzleStreak}",
                    showFlame = profile.puzzleStreak > 0
                )
                StatBlock(
                    label = stringResource(R.string.puzzles_solved),
                    value = "${profile.solvedPuzzleIds.size}/${PuzzleLibrary.puzzles.size}"
                )
            }
        }

        // Motif Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PuzzleLibrary.themes.forEach { theme ->
                FilterChip(
                    selected = selectedTheme == theme,
                    onClick = { selectedTheme = theme; puzzleIndex = 0 },
                    label = { Text(theme) }
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Puzzle Header
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = puzzle.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${puzzle.theme} · #${puzzleIndex + 1} of ${filtered.size}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (puzzle.id in profile.solvedPuzzleIds) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Previously solved",
                        tint = MoveBestColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "${puzzle.rating}",
                        style = EvalTextStyle,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Board
            ChessBoardView(
                position = position,
                boardTheme = boardTheme,
                pieceSet = pieceSet,
                flipped = flipped,
                interactive = !pendingReply && feedback != PuzzleFeedback.SOLVED && feedback != PuzzleFeedback.REVEALED,
                showCoordinates = profile.showCoordinates,
                showLegalMoves = profile.showLegalMoves,
                lastMove = lastMove,
                selectedSquare = selectedSq,
                legalTargets = legalTargets,
                hintSquare = hintSquare,
                arrows = arrows,
                onSquareTap = { sq ->
                    if (selectedSq != null) {
                        if (selectedSq == sq) {
                            selectedSq = null; legalTargets = emptyList(); return@ChessBoardView
                        }
                        if (legalTargets.any { it.to == sq }) {
                            tryPair(selectedSq!!, sq); return@ChessBoardView
                        }
                    }
                    val p = position.pieceAt(sq)
                    if (p != null && p.color == playerColor && position.sideToMove == playerColor) {
                        selectedSq = sq
                        legalTargets = position.generateLegalMoves(sq)
                    } else {
                        selectedSq = null; legalTargets = emptyList()
                    }
                },
                onDragStartSquare = { sq ->
                    val p = position.pieceAt(sq)
                    if (p != null && p.color == playerColor && position.sideToMove == playerColor) {
                        selectedSq = sq
                        legalTargets = position.generateLegalMoves(sq)
                    }
                },
                onDragMove = { from, to -> tryPair(from, to) },
                modifier = Modifier.fillMaxWidth()
            )

            // Feedback Banner
            val (bannerBg, bannerFg, bannerText, bannerIcon) = when (feedback) {
                PuzzleFeedback.PROMPT -> Quad(
                    MaterialTheme.colorScheme.surfaceContainer,
                    MaterialTheme.colorScheme.onSurface,
                    if (playerColor == PieceColor.WHITE) stringResource(R.string.puzzles_your_turn_white)
                    else stringResource(R.string.puzzles_your_turn_black),
                    null
                )
                PuzzleFeedback.STEP_OK -> Quad(
                    MoveBestColor.copy(alpha = 0.16f),
                    MoveBestColor,
                    stringResource(R.string.puzzles_correct_step),
                    Icons.Rounded.CheckCircle
                )
                PuzzleFeedback.WRONG -> Quad(
                    MoveBlunderColor.copy(alpha = 0.16f),
                    MoveBlunderColor,
                    stringResource(R.string.puzzles_wrong_msg),
                    Icons.Rounded.ErrorOutline
                )
                PuzzleFeedback.SOLVED -> Quad(
                    MoveBestColor.copy(alpha = 0.18f),
                    MoveBestColor,
                    "${stringResource(R.string.puzzles_solved_msg)} ${puzzle.explanation}",
                    Icons.Rounded.CheckCircle
                )
                PuzzleFeedback.REVEALED -> Quad(
                    MaterialTheme.colorScheme.primaryContainer,
                    MaterialTheme.colorScheme.onPrimaryContainer,
                    puzzle.explanation,
                    Icons.Rounded.Visibility
                )
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = bannerBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (bannerIcon != null) {
                            Icon(bannerIcon, null, tint = bannerFg, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = bannerText,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = bannerFg
                        )
                    }
                    if (hintLevel >= 1 && feedback != PuzzleFeedback.SOLVED) {
                        Text(
                            text = "Hint: ${puzzle.hint}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Actions
            if (feedback == PuzzleFeedback.SOLVED || feedback == PuzzleFeedback.REVEALED) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { resetPuzzle() }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_retry))
                    }
                    OutlinedButton(onClick = { onAnalyzeFen(puzzle.fen) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Analytics, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Board")
                    }
                    Button(
                        onClick = { puzzleIndex = (puzzleIndex + 1) % filtered.size },
                        modifier = Modifier
                            .weight(1.25f)
                            .testTag("next_puzzle_button")
                    ) {
                        Text("Next")
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(18.dp))
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(
                        onClick = { hintLevel = (hintLevel + 1).coerceAtMost(2) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("puzzle_hint_button")
                    ) {
                        Icon(Icons.Rounded.Lightbulb, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (hintLevel == 0) stringResource(R.string.action_hint) else "Show Move")
                    }
                    OutlinedButton(
                        onClick = {
                            if (!ratedRecorded) {
                                sessionVm.recordPuzzleOutcome(puzzle.id, puzzle.rating, solved = false, alreadyAttempted = false)
                                ratedRecorded = true
                            }
                            var cur = ChessPosition.fromFen(puzzle.fen) ?: position
                            for (uci in puzzle.solutionUci) {
                                val m = cur.parseUciMove(uci) ?: break
                                cur = cur.makeMove(m)
                                lastMove = m.from to m.to
                            }
                            position = cur
                            stepIdx = puzzle.solutionUci.size
                            feedback = PuzzleFeedback.REVEALED
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Visibility, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_solution))
                    }
                    OutlinedButton(
                        onClick = { puzzleIndex = (puzzleIndex + 1) % filtered.size }
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = stringResource(R.string.action_next_puzzle))
                    }
                }
            }
        }
    }

    pendingPromo?.let { p ->
        PromotionPickerDialog(
            color = p.color,
            pieceSet = pieceSet,
            onSelect = { type: PieceType ->
                val move = position.generateLegalMoves(p.from).firstOrNull { it.to == p.to && it.promotion == type }
                pendingPromo = null
                if (move != null) submitMove(move)
            },
            onDismiss = { pendingPromo = null }
        )
    }

    if (showCatalog) {
        AlertDialog(
            onDismissRequest = { showCatalog = false },
            title = { Text("Tactics Library (${filtered.size})", style = MaterialTheme.typography.headlineSmall) },
            text = {
                LazyColumn(
                    modifier = Modifier.height(360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    itemsIndexed(filtered, key = { _, item -> item.id }) { idx, item ->
                        val solved = item.id in profile.solvedPuzzleIds
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (idx == puzzleIndex) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    puzzleIndex = idx
                                    showCatalog = false
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${item.theme} · ${item.rating}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (solved) {
                                    Icon(Icons.Rounded.CheckCircle, "Solved", tint = MoveBestColor, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCatalog = false }) { Text(stringResource(R.string.action_close)) } }
        )
    }
}

@Composable
private fun StatBlock(label: String, value: String, highlight: Boolean = false, showFlame: Boolean = false) {
    Column {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFB7B3A8)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showFlame) {
                Icon(
                    imageVector = Icons.Rounded.LocalFireDepartment,
                    contentDescription = null,
                    tint = Color(0xFFE6A24C),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(2.dp))
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = if (highlight) Color(0xFFE0B46A) else Color(0xFFF3EFE6)
            )
        }
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
