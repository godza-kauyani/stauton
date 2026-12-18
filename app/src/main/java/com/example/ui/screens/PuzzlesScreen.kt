package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.chess.ChessMove
import com.example.chess.ChessPosition
import com.example.chess.ChessPuzzle
import com.example.chess.ChessSound
import com.example.chess.LichessPuzzleParser
import com.example.chess.PieceColor
import com.example.chess.PieceType
import com.example.chess.PuzzleDifficulty
import com.example.chess.SoundPlayer
import com.example.chess.Squares
import com.example.ui.components.BoardArrow
import com.example.ui.components.ChessBoardView
import com.example.ui.components.PromotionPickerDialog
import com.example.ui.theme.BoardLightClassic
import com.example.ui.theme.BoardThemeSpec
import com.example.ui.theme.BoardThemes
import com.example.ui.theme.EvalTextStyle
import com.example.ui.theme.HintArrowColor
import com.example.ui.theme.MoveBestColor
import com.example.ui.theme.MoveBlunderColor
import com.example.ui.theme.PieceSetStyle
import com.example.ui.viewmodel.AppSessionViewModel
import com.example.ui.viewmodel.PendingPromotion
import com.example.ui.viewmodel.PuzzleViewModel
import kotlinx.coroutines.delay

private enum class PuzzleFeedback {
    PROMPT,
    STEP_OK,
    WRONG,
    SOLVED,
    REVEALED
}

// */* ensures Android SAF lets users select .csv.zst archives as well as .csv and .csv.gz;
// LichessPuzzleRepository inspects magic bytes before parsing.
private val PUZZLE_FILE_MIME_TYPES = arrayOf("*/*")

@Composable
fun PuzzlesScreen(
    sessionVm: AppSessionViewModel,
    puzzleVm: PuzzleViewModel,
    onAnalyzeFen: (String) -> Unit
) {
    val context = LocalContext.current
    val profile by sessionVm.profile.collectAsStateWithLifecycle()
    val uiState by puzzleVm.uiState.collectAsStateWithLifecycle()

    val userRating = profile.puzzleRating.toInt()
    val combinedSolved = remember(uiState.localSolvedIds, profile.solvedPuzzleIds) {
        uiState.localSolvedIds + profile.solvedPuzzleIds
    }

    LaunchedEffect(profile.userId) {
        puzzleVm.ensureInitialized(userRating, profile.solvedPuzzleIds)
    }
    LaunchedEffect(profile.solvedPuzzleIds) {
        if (profile.solvedPuzzleIds.isNotEmpty()) {
            puzzleVm.syncCloudSolvedIds(profile.solvedPuzzleIds)
        }
    }

    var showFilters by rememberSaveable { mutableStateOf(false) }
    var showCatalog by rememberSaveable { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showLookup by rememberSaveable { mutableStateOf(false) }
    var showDbManager by rememberSaveable { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            puzzleVm.importFile(uri) { msg -> sessionVm.emitMessage(msg) }
        }
    }

    val boardTheme = remember(
        profile.boardThemeId,
        profile.customLightHex,
        profile.customDarkHex,
        profile.customHighlightHex
    ) {
        BoardThemes.resolve(
            profile.boardThemeId,
            profile.customLightHex ?: BoardThemes.DEFAULT_CUSTOM_LIGHT,
            profile.customDarkHex ?: BoardThemes.DEFAULT_CUSTOM_DARK,
            profile.customHighlightHex ?: BoardThemes.DEFAULT_CUSTOM_HIGHLIGHT
        )
    }
    val pieceSet = remember(profile.pieceSetId) { PieceSetStyle.fromId(profile.pieceSetId) }

    val puzzleIndex = remember(uiState.queue, uiState.currentPuzzleId) {
        uiState.queue.indexOfFirst { it.id == uiState.currentPuzzleId }.coerceAtLeast(0)
    }
    val puzzle = uiState.queue.getOrNull(puzzleIndex)
    val offlineReady = uiState.totalDbCount > 0
    val hasActiveFilter = uiState.selectedTheme != "mix" || uiState.difficulty != PuzzleDifficulty.NORMAL

    val activeFilterLabel = remember(uiState.selectedTheme, uiState.difficulty) {
        buildList {
            if (uiState.selectedTheme != "mix") {
                val label = LichessPuzzleParser.themeOptions
                    .firstOrNull { it.key == uiState.selectedTheme }?.label
                    ?: LichessPuzzleParser.formatThemeTag(uiState.selectedTheme)
                add(label)
            }
            if (uiState.selectedTheme != "daily" && uiState.difficulty != PuzzleDifficulty.NORMAL) {
                add(uiState.difficulty.label)
            }
        }.joinToString(" · ")
    }

    @Composable
    fun MinimalTopBar(inSidePane: Boolean) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (inSidePane) 4.dp else 16.dp,
                    end = if (inSidePane) 0.dp else 4.dp,
                    top = if (inSidePane) 0.dp else 2.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (offlineReady) {
                    Text(
                        text = profile.puzzleRating.toString(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1
                    )
                    if (profile.puzzleStreak > 0L) {
                        Spacer(Modifier.width(10.dp))
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = profile.puzzleStreak.toString(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    if (activeFilterLabel.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "· $activeFilterLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.puzzles_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1
                    )
                }
            }

            if (offlineReady) {
                IconButton(
                    onClick = { showFilters = true },
                    modifier = Modifier.testTag("puzzle_filter_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = stringResource(R.string.cd_puzzle_filters),
                            tint = if (hasActiveFilter) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        if (hasActiveFilter) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                    }
                }
            }

            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.testTag("puzzle_more_button")
                ) {
                    if (uiState.download.active && offlineReady) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.cd_puzzle_options),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    if (offlineReady) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "${stringResource(R.string.puzzles_queue_menu)} (${uiState.queue.size})"
                                )
                            },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, null) },
                            enabled = uiState.queue.isNotEmpty(),
                            onClick = {
                                showMenu = false
                                showCatalog = true
                            },
                            modifier = Modifier.testTag("puzzle_catalog_button")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.puzzles_shuffle_menu)) },
                            leadingIcon = { Icon(Icons.Rounded.Shuffle, null) },
                            onClick = {
                                showMenu = false
                                puzzleVm.shuffleOfflineBatch(userRating)
                            },
                            modifier = Modifier.testTag("puzzle_menu_shuffle")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.puzzles_lookup_menu)) },
                            leadingIcon = { Icon(Icons.Rounded.Search, null) },
                            onClick = {
                                showMenu = false
                                puzzleVm.clearLookupError()
                                showLookup = true
                            },
                            modifier = Modifier.testTag("puzzle_menu_lookup")
                        )
                        HorizontalDivider()
                    }
                    DropdownMenuItem(
                        text = {
                            val label = if (uiState.download.active) {
                                "Downloading database…"
                            } else if (offlineReady) {
                                "${stringResource(R.string.puzzles_db_manager_menu)} (${LichessPuzzleParser.formatCount(uiState.totalDbCount)})"
                            } else {
                                stringResource(R.string.puzzles_db_manager_menu)
                            }
                            Text(label)
                        },
                        leadingIcon = { Icon(Icons.Rounded.Storage, null) },
                        onClick = {
                            showMenu = false
                            showDbManager = true
                        },
                        modifier = Modifier.testTag("puzzle_menu_db")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.puzzles_import_file_menu)) },
                        leadingIcon = { Icon(Icons.Rounded.FileOpen, null) },
                        onClick = {
                            showMenu = false
                            filePicker.launch(PUZZLE_FILE_MIME_TYPES)
                        },
                        modifier = Modifier.testTag("puzzle_menu_import")
                    )
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isSideBySide = maxWidth >= 720.dp || (maxWidth > maxHeight && maxWidth >= 480.dp)
            val compactHeight = maxHeight < 500.dp
            val showPuzzle = offlineReady && puzzle != null && !(uiState.download.active && uiState.queue.isEmpty())

            if (showPuzzle && puzzle != null) {
                val onOpenLichess: (String) -> Unit = { id ->
                    val url = "https://lichess.org/training/$id"
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                    } catch (_: ActivityNotFoundException) {
                        sessionVm.emitMessage("No browser available to open Lichess.")
                    }
                }
                val onRecordOutcome: (Boolean, Boolean) -> Unit = { solved, alreadyAttempted ->
                    if (solved) puzzleVm.recordSolvedLocally(puzzle.id)
                    sessionVm.recordPuzzleOutcome(puzzle.id, puzzle.rating, solved, alreadyAttempted)
                }

                if (isSideBySide) {
                    val outerPadH = if (compactHeight) 6.dp else 10.dp
                    val outerPadV = if (compactHeight) 2.dp else 6.dp
                    val paneGap = if (compactHeight) 10.dp else 14.dp
                    val minSidePane = if (compactHeight) minOf(232.dp, maxWidth * 0.40f) else minOf(280.dp, maxWidth * 0.36f)
                    val maxBoardByHeight = (maxHeight - outerPadV * 2).coerceAtLeast(180.dp)
                    val maxBoardByWidth = (maxWidth - outerPadH * 2 - paneGap - minSidePane).coerceAtLeast(180.dp)
                    val boardSize = minOf(maxBoardByHeight, maxBoardByWidth, 760.dp)

                    ActivePuzzleBoardSection(
                        puzzle = puzzle,
                        previouslySolved = puzzle.id in combinedSolved,
                        boardTheme = boardTheme,
                        pieceSet = pieceSet,
                        showCoordinates = profile.showCoordinates,
                        showLegalMoves = profile.showLegalMoves,
                        onRecordOutcome = onRecordOutcome,
                        onAnalyzeFen = onAnalyzeFen,
                        onOpenOnLichess = onOpenLichess,
                        onNextPuzzle = { puzzleVm.advanceNext(userRating) },
                        isSideBySide = true,
                        boardSize = boardSize,
                        outerPadH = outerPadH,
                        outerPadV = outerPadV,
                        paneGap = paneGap,
                        topBar = { MinimalTopBar(inSidePane = true) }
                    )
                } else {
                    val boardSize = minOf(
                        maxWidth - 4.dp,
                        (maxHeight - 160.dp).coerceAtLeast(220.dp),
                        680.dp
                    )
                    ActivePuzzleBoardSection(
                        puzzle = puzzle,
                        previouslySolved = puzzle.id in combinedSolved,
                        boardTheme = boardTheme,
                        pieceSet = pieceSet,
                        showCoordinates = profile.showCoordinates,
                        showLegalMoves = profile.showLegalMoves,
                        onRecordOutcome = onRecordOutcome,
                        onAnalyzeFen = onAnalyzeFen,
                        onOpenOnLichess = onOpenLichess,
                        onNextPuzzle = { puzzleVm.advanceNext(userRating) },
                        isSideBySide = false,
                        boardSize = boardSize,
                        topBar = { MinimalTopBar(inSidePane = false) }
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    MinimalTopBar(inSidePane = false)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            !offlineReady || (uiState.download.active && uiState.queue.isEmpty()) -> {
                                OfflineDbSetupCard(
                                    initializing = uiState.initializing,
                                    download = uiState.download,
                                    onSelectPack = { pack ->
                                        puzzleVm.startDownload(pack) { msg -> sessionVm.emitMessage(msg) }
                                    },
                                    onCancel = {
                                        puzzleVm.cancelTransfer { msg -> sessionVm.emitMessage(msg) }
                                    },
                                    onImportFile = { filePicker.launch(PUZZLE_FILE_MIME_TYPES) }
                                )
                            }
                            uiState.querying -> {
                                CircularProgressIndicator()
                            }
                            else -> {
                                val themeLabel = LichessPuzzleParser.themeOptions
                                    .firstOrNull { it.key == uiState.selectedTheme }?.label
                                    ?: LichessPuzzleParser.formatThemeTag(uiState.selectedTheme)
                                OfflineDbNoMatchesCard(
                                    themeLabel = themeLabel,
                                    totalDbCount = uiState.totalDbCount,
                                    onShowMix = {
                                        puzzleVm.selectTheme("mix", userRating)
                                        puzzleVm.selectDifficulty(PuzzleDifficulty.NORMAL, userRating)
                                    },
                                    onManageDb = { showDbManager = true }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (uiState.download.active && offlineReady) {
            val frac = uiState.download.fraction
            if (frac != null) {
                LinearProgressIndicator(
                    progress = { frac },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .align(Alignment.TopCenter)
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .align(Alignment.TopCenter)
                )
            }
        }
    }

    if (showFilters) {
        PuzzleFilterDialog(
            rating = profile.puzzleRating,
            streak = profile.puzzleStreak,
            solvedCount = profile.puzzlesSolved,
            selectedTheme = uiState.selectedTheme,
            difficulty = uiState.difficulty,
            onSelectTheme = { puzzleVm.selectTheme(it, userRating) },
            onSelectDifficulty = { puzzleVm.selectDifficulty(it, userRating) },
            onReset = {
                puzzleVm.selectTheme("mix", userRating)
                puzzleVm.selectDifficulty(PuzzleDifficulty.NORMAL, userRating)
            },
            onDismiss = { showFilters = false }
        )
    }

    if (showDbManager) {
        OfflineDbManagerDialog(
            totalCount = uiState.totalDbCount,
            sizeBytes = uiState.dbSizeBytes,
            metadata = uiState.metadata,
            download = uiState.download,
            onSelectPack = { pack ->
                puzzleVm.startDownload(pack) { msg -> sessionVm.emitMessage(msg) }
            },
            onCancel = {
                puzzleVm.cancelTransfer { msg -> sessionVm.emitMessage(msg) }
            },
            onImportFile = { filePicker.launch(PUZZLE_FILE_MIME_TYPES) },
            onClearDatabase = {
                puzzleVm.clearLocalDatabase { msg -> sessionVm.emitMessage(msg) }
            },
            onDismiss = { showDbManager = false }
        )
    }

    if (showCatalog) {
        PuzzleQueueDialog(
            queue = uiState.queue,
            currentPuzzleId = puzzle?.id,
            solvedIds = combinedSolved,
            onSelect = { id -> puzzleVm.selectPuzzle(id) },
            onDismiss = { showCatalog = false }
        )
    }

    if (showLookup) {
        PuzzleLookupDialog(
            totalDbCount = uiState.totalDbCount,
            error = uiState.lookupError,
            onInputChange = { puzzleVm.clearLookupError() },
            onLookup = { raw ->
                puzzleVm.lookupOfflineById(raw) { showLookup = false }
            },
            onDismiss = { showLookup = false }
        )
    }
}

@Composable
private fun ActivePuzzleBoardSection(
    puzzle: ChessPuzzle,
    previouslySolved: Boolean,
    boardTheme: BoardThemeSpec,
    pieceSet: PieceSetStyle,
    showCoordinates: Boolean,
    showLegalMoves: Boolean,
    onRecordOutcome: (solved: Boolean, alreadyAttempted: Boolean) -> Unit,
    onAnalyzeFen: (String) -> Unit,
    onOpenOnLichess: (String) -> Unit,
    onNextPuzzle: () -> Unit,
    isSideBySide: Boolean,
    boardSize: Dp,
    outerPadH: Dp = 6.dp,
    outerPadV: Dp = 2.dp,
    paneGap: Dp = 10.dp,
    topBar: @Composable () -> Unit
) {
    val hasSetup = puzzle.preSetupFen != null && puzzle.setupMoveUci != null
    var replayNonce by rememberSaveable(puzzle.id) { mutableIntStateOf(0) }
    var stepIdx by rememberSaveable(puzzle.id) { mutableIntStateOf(0) }
    var feedback by rememberSaveable(puzzle.id) { mutableStateOf(PuzzleFeedback.PROMPT) }
    var hintLevel by rememberSaveable(puzzle.id) { mutableIntStateOf(0) }
    var ratedRecorded by rememberSaveable(puzzle.id) { mutableStateOf(false) }

    val needsSetupAnimation = hasSetup && stepIdx == 0 && feedback == PuzzleFeedback.PROMPT
    var position by remember(puzzle.id, replayNonce) {
        val base = ChessPosition.fromFen(if (needsSetupAnimation) puzzle.preSetupFen!! else puzzle.fen)
            ?: ChessPosition.initial()
        var cur = base
        if (!needsSetupAnimation) {
            for (uci in puzzle.solutionUci.take(stepIdx)) {
                val m = cur.parseUciMove(uci) ?: break
                cur = cur.makeMove(m)
            }
        }
        mutableStateOf(cur)
    }
    var setupReady by remember(puzzle.id, replayNonce) { mutableStateOf(!needsSetupAnimation) }
    var selectedSq by remember(puzzle.id) { mutableStateOf<Int?>(null) }
    var legalTargets by remember(puzzle.id) { mutableStateOf<List<ChessMove>>(emptyList()) }
    var lastMove by remember(puzzle.id, replayNonce) {
        val restored = if (!needsSetupAnimation && stepIdx > 0) {
            val uci = puzzle.solutionUci.getOrNull(stepIdx - 1)
            if (uci != null && uci.length >= 4) {
                val f = Squares.fromAlgebraic(uci.substring(0, 2))
                val t = Squares.fromAlgebraic(uci.substring(2, 4))
                if (f != null && t != null) f to t else null
            } else null
        } else null
        mutableStateOf<Pair<Int, Int>?>(restored)
    }
    var pendingReply by rememberSaveable(puzzle.id) { mutableStateOf(false) }
    var pendingPromo by remember(puzzle.id) { mutableStateOf<PendingPromotion?>(null) }

    val playerColor = remember(puzzle.id) {
        (ChessPosition.fromFen(puzzle.fen) ?: ChessPosition.initial()).sideToMove
    }
    val flipped = playerColor == PieceColor.BLACK

    LaunchedEffect(puzzle.id, replayNonce) {
        if (needsSetupAnimation) {
            delay(260)
            val pre = ChessPosition.fromFen(puzzle.preSetupFen!!)
            val setupMove = pre?.parseUciMove(puzzle.setupMoveUci!!)
            if (pre != null && setupMove != null) {
                position = pre.makeMove(setupMove)
                lastMove = setupMove.from to setupMove.to
                SoundPlayer.play(if (setupMove.capture) ChessSound.CAPTURE else ChessSound.MOVE)
            } else {
                position = ChessPosition.fromFen(puzzle.fen) ?: ChessPosition.initial()
            }
            setupReady = true
        }
    }

    LaunchedEffect(puzzle.id, pendingReply, stepIdx) {
        if (pendingReply && stepIdx < puzzle.solutionUci.size) {
            delay(320)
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
        stepIdx = 0
        selectedSq = null
        legalTargets = emptyList()
        feedback = PuzzleFeedback.PROMPT
        hintLevel = 0
        pendingReply = false
        pendingPromo = null
        replayNonce++
    }

    fun submitMove(move: ChessMove) {
        if (!setupReady || feedback == PuzzleFeedback.SOLVED || feedback == PuzzleFeedback.REVEALED || pendingReply) return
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
                onRecordOutcome(true, ratedRecorded)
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
            onRecordOutcome(false, ratedRecorded)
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

    val isFinished = feedback == PuzzleFeedback.SOLVED || feedback == PuzzleFeedback.REVEALED

    @Composable
    fun StatusLine(modifier: Modifier = Modifier) {
        val (fg, label, icon) = when (feedback) {
            PuzzleFeedback.PROMPT -> Triple(
                MaterialTheme.colorScheme.onBackground,
                if (playerColor == PieceColor.WHITE) stringResource(R.string.status_white_to_move)
                else stringResource(R.string.status_black_to_move),
                null
            )
            PuzzleFeedback.STEP_OK -> Triple(
                MoveBestColor,
                stringResource(R.string.puzzles_step_ok_short),
                Icons.Rounded.CheckCircle
            )
            PuzzleFeedback.WRONG -> Triple(
                MoveBlunderColor,
                stringResource(R.string.puzzles_wrong_short),
                Icons.Rounded.ErrorOutline
            )
            PuzzleFeedback.SOLVED -> Triple(
                MoveBestColor,
                stringResource(R.string.puzzles_solved_short),
                Icons.Rounded.CheckCircle
            )
            PuzzleFeedback.REVEALED -> Triple(
                MaterialTheme.colorScheme.primary,
                stringResource(R.string.puzzles_revealed_short),
                Icons.Rounded.Visibility
            )
        }

        Row(
            modifier = modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(16.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(13.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(
                            if (playerColor == PieceColor.WHITE) BoardLightClassic
                            else MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(3.dp))
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (feedback == PuzzleFeedback.PROMPT) FontWeight.Medium else FontWeight.SemiBold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (previouslySolved) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Previously solved",
                    tint = MoveBestColor.copy(alpha = 0.85f),
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = puzzle.rating.toString(),
                style = EvalTextStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    @Composable
    fun PuzzleBoard(modifier: Modifier) {
        ChessBoardView(
            position = position,
            boardTheme = boardTheme,
            pieceSet = pieceSet,
            flipped = flipped,
            interactive = setupReady && !pendingReply && !isFinished,
            showCoordinates = showCoordinates,
            showLegalMoves = showLegalMoves,
            lastMove = lastMove,
            selectedSquare = selectedSq,
            legalTargets = legalTargets,
            hintSquare = hintSquare,
            arrows = arrows,
            onSquareTap = { sq ->
                if (selectedSq != null) {
                    if (selectedSq == sq) {
                        selectedSq = null
                        legalTargets = emptyList()
                        return@ChessBoardView
                    }
                    if (legalTargets.any { it.to == sq }) {
                        tryPair(selectedSq!!, sq)
                        return@ChessBoardView
                    }
                }
                val p = position.pieceAt(sq)
                if (p != null && p.color == playerColor && position.sideToMove == playerColor) {
                    selectedSq = sq
                    legalTargets = position.generateLegalMoves(sq)
                } else {
                    selectedSq = null
                    legalTargets = emptyList()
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
            modifier = modifier
        )
    }

    @Composable
    fun SubtleDetails(
        centered: Boolean,
        modifier: Modifier = Modifier,
        contentPadding: PaddingValues = PaddingValues()
    ) {
        val showHint = hintLevel >= 1 && !isFinished && puzzle.hint.isNotBlank()
        val showSummary = isFinished
        AnimatedVisibility(
            visible = showHint || showSummary,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
            modifier = modifier
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (showHint) {
                    Text(
                        text = puzzle.hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = if (centered) TextAlign.Center else TextAlign.Start
                    )
                }
                if (showSummary) {
                    if (puzzle.explanation.isNotBlank()) {
                        Text(
                            text = puzzle.explanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = if (centered) TextAlign.Center else TextAlign.Start
                        )
                    }
                    if (!puzzle.opening.isNullOrBlank()) {
                        Text(
                            text = puzzle.opening,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                            textAlign = if (centered) TextAlign.Center else TextAlign.Start
                        )
                    }
                    PuzzleThemeTagsRow(themes = puzzle.themes, centered = centered)
                }
            }
        }
    }

    @Composable
    fun QuietActions(modifier: Modifier = Modifier) {
        val mutedColors = ButtonDefaults.textButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (isFinished) {
            Column(
                modifier = modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Button(
                    onClick = onNextPuzzle,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("next_puzzle_button")
                ) {
                    Text(stringResource(R.string.action_next_puzzle))
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(18.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    TextButton(
                        onClick = { resetPuzzle() },
                        colors = mutedColors,
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("puzzle_retry_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, null, Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.action_retry), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    TextButton(
                        onClick = { onAnalyzeFen(puzzle.fen) },
                        colors = mutedColors,
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("puzzle_board_button")
                    ) {
                        Icon(Icons.Rounded.Analytics, null, Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.puzzles_open_board), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    TextButton(
                        onClick = { onOpenOnLichess(puzzle.id) },
                        colors = mutedColors,
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("puzzle_open_lichess_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.puzzles_open_lichess), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        } else {
            Row(
                modifier = modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { hintLevel = (hintLevel + 1).coerceAtMost(2) },
                    enabled = setupReady,
                    colors = if (hintLevel > 0) {
                        ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                    } else {
                        mutedColors
                    },
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("puzzle_hint_button")
                ) {
                    Icon(Icons.Rounded.Lightbulb, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (hintLevel == 0) stringResource(R.string.action_hint) else "Move",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(
                    onClick = {
                        if (!ratedRecorded) {
                            onRecordOutcome(false, false)
                            ratedRecorded = true
                        }
                        var cur = ChessPosition.fromFen(puzzle.fen) ?: position
                        for (uci in puzzle.solutionUci) {
                            val m = cur.parseUciMove(uci) ?: break
                            cur = cur.makeMove(m)
                            lastMove = m.from to m.to
                        }
                        position = cur
                        setupReady = true
                        stepIdx = puzzle.solutionUci.size
                        feedback = PuzzleFeedback.REVEALED
                    },
                    colors = mutedColors,
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("puzzle_solution_button")
                ) {
                    Icon(Icons.Rounded.Visibility, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(stringResource(R.string.action_solution), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                TextButton(
                    onClick = onNextPuzzle,
                    colors = mutedColors,
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("skip_puzzle_button")
                ) {
                    Text(stringResource(R.string.puzzles_skip), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }

    if (isSideBySide) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = outerPadH, vertical = outerPadV),
            horizontalArrangement = Arrangement.spacedBy(paneGap, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PuzzleBoard(modifier = Modifier.size(boardSize))
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                val paneHeight = maxHeight
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = paneHeight)
                            .padding(end = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        topBar()
                        Column(
                            modifier = Modifier
                                .widthIn(max = 380.dp)
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 12.dp)
                        ) {
                            StatusLine()
                            SubtleDetails(
                                centered = false,
                                contentPadding = PaddingValues(top = 10.dp)
                            )
                            Spacer(Modifier.height(14.dp))
                            QuietActions()
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            topBar()
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val viewportHeight = maxHeight
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = viewportHeight)
                            .padding(bottom = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        StatusLine(
                            modifier = Modifier
                                .width(boardSize)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                        PuzzleBoard(modifier = Modifier.size(boardSize))
                        SubtleDetails(
                            centered = true,
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp),
                            modifier = Modifier.width(boardSize)
                        )
                        QuietActions(
                            modifier = Modifier
                                .padding(horizontal = 12.dp)
                                .padding(top = 6.dp)
                        )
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
}
