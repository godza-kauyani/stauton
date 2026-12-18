package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.automirrored.rounded.LastPage
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.chess.ChessPosition
import com.example.chess.EngineEvaluation
import com.example.chess.MoveClassification
import com.example.chess.MoveRecord
import com.example.chess.OpeningBook
import com.example.chess.PgnCodec
import com.example.chess.classifyMove
import com.example.chess.computeAccuracyPercent
import com.example.chess.formatSanDisplay
import com.example.data.PgnFileHelper
import com.example.data.SavedGame
import com.example.data.UiState
import com.example.ui.components.ChessBoardView
import com.example.ui.components.EvaluationBar
import com.example.ui.components.EvaluationGraph
import com.example.ui.components.classificationColor
import com.example.ui.theme.BoardThemes
import com.example.ui.theme.EvalTextStyle
import com.example.ui.theme.NotationTextStyle
import com.example.ui.theme.PieceSetStyle
import com.example.ui.viewmodel.AppSessionViewModel
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun AnalysisScreen(
    gameId: String,
    sessionVm: AppSessionViewModel,
    onBack: () -> Unit
) {
    val profile by sessionVm.profile.collectAsStateWithLifecycle()
    val gamesState by sessionVm.gamesState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val game: SavedGame? = when (val s = gamesState) {
        is UiState.Success -> s.data.firstOrNull { it.id == gameId }
        else -> null
    }

    if (game == null) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back))
                }
                Text(stringResource(R.string.nav_analysis), style = MaterialTheme.typography.titleLarge)
            }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Game not found in archive.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }

    val parsed = remember(game.id, game.pgn) { PgnCodec.parse(game.pgn).getOrNull() }
    var moves by remember(game.id) { mutableStateOf(parsed?.moves ?: emptyList()) }
    val startFen = parsed?.startFen ?: ChessPosition.START_FEN

    var evalsCp by remember(game.id) {
        mutableStateOf(
            game.evalsCp?.map { it.toInt() } ?: List((parsed?.moves?.size ?: 0) + 1) { 0 }
        )
    }
    var whiteAcc by remember(game.id) { mutableStateOf(game.whiteAccuracy) }
    var blackAcc by remember(game.id) { mutableStateOf(game.blackAccuracy) }
    var viewPly by rememberSaveable(game.id) { mutableIntStateOf(0) }
    var flipped by rememberSaveable(game.id) { mutableStateOf(false) }
    var analyzing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var notes by rememberSaveable(game.id) { mutableStateOf(game.notes) }
    var showExport by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(game.evalsCp) {
        if (game.evalsCp != null && game.evalsCp.isNotEmpty() && !analyzing) {
            evalsCp = game.evalsCp.map { it.toInt() }
            whiteAcc = game.whiteAccuracy
            blackAcc = game.blackAccuracy
        }
    }

    val safePly = viewPly.coerceIn(0, moves.size)
    val currentPos = remember(startFen, moves, safePly) {
        val fen = if (safePly == 0) startFen else moves[safePly - 1].fenAfter
        ChessPosition.fromFen(fen) ?: ChessPosition.initial()
    }
    val currentEval = remember(evalsCp, safePly, moves) {
        val cp = evalsCp.getOrElse(safePly) { 0 }
        val rec = if (safePly > 0) moves[safePly - 1] else null
        EngineEvaluation(scoreCp = cp, mateIn = rec?.mateIn)
    }

    val boardTheme = remember(profile.boardThemeId, profile.customLightHex, profile.customDarkHex, profile.customHighlightHex) {
        BoardThemes.resolve(
            profile.boardThemeId,
            profile.customLightHex ?: BoardThemes.DEFAULT_CUSTOM_LIGHT,
            profile.customDarkHex ?: BoardThemes.DEFAULT_CUSTOM_DARK,
            profile.customHighlightHex ?: BoardThemes.DEFAULT_CUSTOM_HIGHLIGHT
        )
    }
    val pieceSet = remember(profile.pieceSetId) { PieceSetStyle.fromId(profile.pieceSetId) }

    fun currentAnnotatedPgn(): String {
        val tags = linkedMapOf(
            "Event" to game.eventName,
            "Site" to game.siteName,
            "Date" to game.datePlayed,
            "White" to game.whiteName,
            "Black" to game.blackName
        )
        if (game.ecoCode.isNotBlank()) tags["ECO"] = game.ecoCode
        if (game.openingName.isNotBlank()) tags["Opening"] = game.openingName
        if (game.termination.isNotBlank()) tags["Termination"] = game.termination
        return PgnCodec.export(tags, moves, game.result, startFen, includeEvals = true)
    }

    val savePgnLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-chess-pgn")
    ) { uri ->
        if (uri != null) {
            val ok = PgnFileHelper.writeTextToUri(context, uri, currentAnnotatedPgn())
            sessionVm.emitMessage(if (ok) "Annotated PGN saved" else "Failed to export PGN")
        }
    }

    fun runReview() {
        if (analyzing || moves.isEmpty()) return
        scope.launch {
            analyzing = true
            progress = 0f
            val updatedMoves = mutableListOf<MoveRecord>()
            val newEvals = mutableListOf<Int>()
            val whiteLosses = mutableListOf<Int>()
            val blackLosses = mutableListOf<Int>()

            var prevPos = ChessPosition.fromFen(startFen) ?: ChessPosition.initial()
            var prevEval = sessionVm.engineCoordinator.evaluateQuick(prevPos, depth = 2)
            newEvals.add(prevEval.effectiveCp())

            val sanSoFar = mutableListOf<String>()
            val total = moves.size.toFloat()

            for ((idx, rec) in moves.withIndex()) {
                val nextPos = ChessPosition.fromFen(rec.fenAfter) ?: prevPos.makeMove(rec.move)
                val nextEval = sessionVm.engineCoordinator.evaluateQuick(nextPos, depth = 2)
                val cpBefore = prevEval.effectiveCp()
                val cpAfter = nextEval.effectiveCp()
                val inBook = startFen == ChessPosition.START_FEN && OpeningBook.isMoveInBook(sanSoFar, rec.san)
                val cls = classifyMove(
                    cpBeforeWhite = cpBefore,
                    cpAfterWhite = cpAfter,
                    byWhite = rec.byWhite,
                    inOpeningBook = inBook,
                    playedUci = rec.move.toUci(),
                    bestUci = prevEval.bestMoveUci
                )
                val loss = if (rec.byWhite) (cpBefore - cpAfter) else (cpAfter - cpBefore)
                if (!inBook) {
                    if (rec.byWhite) whiteLosses.add(loss.coerceAtLeast(0)) else blackLosses.add(loss.coerceAtLeast(0))
                }
                val bestSan = prevEval.bestMoveUci?.let { uci ->
                    prevPos.parseUciMove(uci)?.let { prevPos.moveToSan(it) }
                }
                updatedMoves.add(
                    rec.copy(
                        evalCp = cpAfter,
                        mateIn = nextEval.mateIn,
                        classification = cls,
                        bestMoveSan = bestSan
                    )
                )
                newEvals.add(cpAfter)
                sanSoFar.add(rec.san)
                prevPos = nextPos
                prevEval = nextEval
                progress = (idx + 1) / total
            }

            val wAcc = computeAccuracyPercent(whiteLosses)
            val bAcc = computeAccuracyPercent(blackLosses)
            moves = updatedMoves
            evalsCp = newEvals
            whiteAcc = wAcc
            blackAcc = bAcc
            analyzing = false

            val annotated = PgnCodec.export(
                tags = mapOf(
                    "Event" to game.eventName,
                    "Site" to game.siteName,
                    "Date" to game.datePlayed,
                    "White" to game.whiteName,
                    "Black" to game.blackName,
                    "ECO" to game.ecoCode,
                    "Opening" to game.openingName,
                    "Termination" to game.termination
                ),
                moves = updatedMoves,
                result = game.result,
                startFen = startFen,
                includeEvals = true
            )
            sessionVm.updateGameAnalysis(
                gameId = game.id,
                whiteAccuracy = wAcc,
                blackAccuracy = bAcc,
                evalsCp = newEvals.map { it.toLong() },
                annotatedPgn = annotated
            )
        }
    }

    @Composable
    fun HeaderBar(compact: Boolean) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 0.dp else 4.dp, vertical = if (compact) 0.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("analysis_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${game.whiteName} vs ${game.blackName}",
                    style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOf(game.result, game.ecoCode, game.openingName).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { showExport = true }, modifier = Modifier.testTag("analysis_export_button")) {
                Icon(Icons.Rounded.Share, stringResource(R.string.cd_export_pgn))
            }
        }
    }

    @Composable
    fun BoardWithEval(boardSize: Dp? = null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (boardSize != null) Modifier.height(boardSize) else Modifier.height(IntrinsicSize.Min)),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            EvaluationBar(
                evaluation = currentEval,
                flipped = flipped,
                modifier = Modifier.fillMaxHeight()
            )
            ChessBoardView(
                position = currentPos,
                boardTheme = boardTheme,
                pieceSet = pieceSet,
                flipped = flipped,
                interactive = false,
                showCoordinates = profile.showCoordinates,
                lastMove = if (safePly > 0) moves[safePly - 1].move.let { it.from to it.to } else null,
                modifier = if (boardSize != null) Modifier.size(boardSize) else Modifier.weight(1f)
            )
        }
    }

    @Composable
    fun StepperBar() {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { viewPly = 0 }, enabled = safePly > 0) {
                    Icon(Icons.Rounded.FirstPage, stringResource(R.string.cd_step_first))
                }
                IconButton(onClick = { viewPly = (safePly - 1).coerceAtLeast(0) }, enabled = safePly > 0) {
                    Icon(Icons.AutoMirrored.Rounded.NavigateBefore, stringResource(R.string.cd_step_prev))
                }
                Text(
                    text = "$safePly / ${moves.size}",
                    style = EvalTextStyle,
                    color = MaterialTheme.colorScheme.primary
                )
                IconButton(onClick = { viewPly = (safePly + 1).coerceAtMost(moves.size) }, enabled = safePly < moves.size) {
                    Icon(Icons.AutoMirrored.Rounded.NavigateNext, stringResource(R.string.cd_step_next))
                }
                IconButton(onClick = { viewPly = moves.size }, enabled = safePly < moves.size) {
                    Icon(Icons.AutoMirrored.Rounded.LastPage, stringResource(R.string.cd_step_last))
                }
                IconButton(onClick = { flipped = !flipped }) {
                    Icon(Icons.Rounded.SwapVert, stringResource(R.string.cd_flip_board))
                }
            }
        }
    }

    @Composable
    fun AnalysisDetails(graphHeight: Dp) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {

                // Run Review CTA / Progress
                if (analyzing) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "${stringResource(R.string.analysis_running)} ${(progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                        )
                    }
                } else {
                    Button(
                        onClick = ::runReview,
                        enabled = moves.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("run_engine_review_button")
                    ) {
                        Icon(Icons.Rounded.AutoGraph, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (whiteAcc != null) "Re-run Engine Review" else stringResource(R.string.analysis_run))
                    }
                }

                // Accuracy cards
                if (whiteAcc != null && blackAcc != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        AccuracyCard(
                            label = stringResource(R.string.analysis_white_acc),
                            player = game.whiteName,
                            accuracy = whiteAcc!!,
                            modifier = Modifier.weight(1f)
                        )
                        AccuracyCard(
                            label = stringResource(R.string.analysis_black_acc),
                            player = game.blackName,
                            accuracy = blackAcc!!,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Evaluation Graph
                Text(stringResource(R.string.analysis_eval_graph), style = MaterialTheme.typography.titleSmall)
                EvaluationGraph(
                    evalsCp = if (whiteAcc != null || game.analyzed) evalsCp else emptyList(),
                    activePly = safePly,
                    onSelectPly = { viewPly = it },
                    modifier = Modifier.height(graphHeight)
                )

                // Move-by-move annotated table
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "Move History",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        if (moves.isEmpty()) {
                            Text(
                                text = "No moves recorded in this game.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        } else {
                            val pairs = moves.chunked(2)
                            pairs.forEachIndexed { rowIdx, pair ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (rowIdx % 2 == 1) MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.45f) else Color.Transparent)
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${pair[0].fullMoveNumber}.",
                                        style = NotationTextStyle.copy(fontSize = 12.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.width(34.dp).padding(start = 6.dp)
                                    )
                                    MoveCell(
                                        record = pair[0],
                                        active = safePly == pair[0].ply,
                                        figurine = profile.figurineNotation,
                                        onClick = { viewPly = pair[0].ply },
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (pair.size > 1) {
                                        MoveCell(
                                            record = pair[1],
                                            active = safePly == pair[1].ply,
                                            figurine = profile.figurineNotation,
                                            onClick = { viewPly = pair[1].ply },
                                            modifier = Modifier.weight(1f)
                                        )
                                    } else {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }

                // Active move detail (when inaccuracy/mistake/blunder)
                val activeRec = if (safePly > 0) moves.getOrNull(safePly - 1) else null
                if (activeRec?.classification != null && activeRec.classification in listOf(
                        MoveClassification.INACCURACY,
                        MoveClassification.MISTAKE,
                        MoveClassification.BLUNDER
                    )
                ) {
                    val c = activeRec.classification
                    val col = classificationColor(c)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = col.copy(alpha = 0.14f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, col.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    ) {
                        Text(
                            text = "${activeRec.san}${c.symbol} — ${c.label}. " +
                                if (!activeRec.bestMoveSan.isNullOrBlank()) "Engine preferred ${activeRec.bestMoveSan}." else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Study Notes
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(2000) },
                    label = { Text("Study notes") },
                    placeholder = { Text("Jot down takeaways, tactical ideas, or key moments…") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { sessionVm.updateGameNotes(game.id, notes) },
                    enabled = notes != game.notes,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Icon(Icons.Rounded.Save, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Notes")
                }

                Spacer(Modifier.height(16.dp))
            }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isSideBySide = maxWidth >= 720.dp || (maxWidth > maxHeight && maxWidth >= 480.dp)
        val compactHeight = maxHeight < 500.dp

        if (isSideBySide) {
            val outerPadH = if (compactHeight) 6.dp else 10.dp
            val outerPadV = if (compactHeight) 2.dp else 6.dp
            val paneGap = if (compactHeight) 10.dp else 14.dp
            val evalBarSpace = 23.dp
            val minSidePane = if (compactHeight) {
                minOf(288.dp, maxWidth * 0.45f)
            } else {
                minOf(320.dp, maxWidth * 0.38f)
            }
            val maxBoardByHeight = (maxHeight - outerPadV * 2).coerceAtLeast(180.dp)
            val maxBoardByWidth = (maxWidth - outerPadH * 2 - paneGap - minSidePane - evalBarSpace).coerceAtLeast(180.dp)
            val boardSize = minOf(maxBoardByHeight, maxBoardByWidth, 760.dp)

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = outerPadH, vertical = outerPadV),
                horizontalArrangement = Arrangement.spacedBy(paneGap, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.width(boardSize + evalBarSpace)) {
                    BoardWithEval(boardSize = boardSize)
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(if (compactHeight) 6.dp else 10.dp)
                ) {
                    HeaderBar(compact = compactHeight)
                    StepperBar()
                    AnalysisDetails(graphHeight = if (compactHeight) 100.dp else 132.dp)
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                HeaderBar(compact = false)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 2.dp)) {
                            BoardWithEval()
                        }
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StepperBar()
                            AnalysisDetails(graphHeight = 132.dp)
                        }
                    }
                }
            }
        }
    }

    if (showExport) {
        val pgn = currentAnnotatedPgn()
        PgnExportDialog(
            pgn = pgn,
            fen = currentPos.toFen(),
            onCopyPgn = {
                PgnFileHelper.copyToClipboard(context, "Annotated PGN", pgn)
                sessionVm.emitMessage("Annotated PGN copied")
            },
            onCopyFen = {
                PgnFileHelper.copyToClipboard(context, "Chess FEN", currentPos.toFen())
                sessionVm.emitMessage("FEN copied")
            },
            onSaveFile = {
                savePgnLauncher.launch("${game.whiteName}_vs_${game.blackName}_analyzed.pgn".replace(" ", "_"))
            },
            onShare = {
                PgnFileHelper.sharePgnFile(context, "${game.whiteName}_vs_${game.blackName}_analyzed.pgn", pgn)
            },
            onDismiss = { showExport = false }
        )
    }
}

@Composable
private fun AccuracyCard(label: String, player: String, accuracy: Double, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = String.format(Locale.US, "%.1f%%", accuracy),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(player, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MoveCell(
    record: MoveRecord,
    active: Boolean,
    figurine: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = formatSanDisplay(record.san, record.byWhite, figurine)
    val cls = record.classification
    val evalStr = record.evalCp?.let { EngineEvaluation(scoreCp = it, mateIn = record.mateIn).formatScore() }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .padding(horizontal = 2.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        if (cls != null && cls != MoveClassification.GOOD) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(classificationColor(cls))
            )
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text = label + (cls?.symbol?.takeIf { it in listOf("?!", "?", "??") } ?: ""),
            style = NotationTextStyle,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (evalStr != null) {
            Text(
                text = evalStr,
                style = EvalTextStyle.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
