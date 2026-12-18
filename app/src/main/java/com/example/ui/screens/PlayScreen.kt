package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.automirrored.rounded.LastPage
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.chess.GameStatus
import com.example.chess.Piece
import com.example.chess.PieceColor
import com.example.chess.PieceType
import com.example.chess.Squares
import com.example.chess.formatSanDisplay
import com.example.data.PgnFileHelper
import com.example.data.UserProfile
import com.example.ui.components.BoardArrow
import com.example.ui.components.CapturedPiecesStrip
import com.example.ui.components.ChessBoardView
import com.example.ui.components.ChessPieceIcon
import com.example.ui.components.EvaluationBar
import com.example.ui.components.PromotionPickerDialog
import com.example.ui.theme.BoardLightClassic
import com.example.ui.theme.BoardThemes
import com.example.ui.theme.ClockTextStyle
import com.example.ui.theme.EngineArrowColor
import com.example.ui.theme.EvalTextStyle
import com.example.ui.theme.HintArrowColor
import com.example.ui.theme.NotationTextStyle
import com.example.ui.theme.PieceSetStyle
import com.example.ui.viewmodel.AppSessionViewModel
import com.example.ui.viewmodel.PlayMode
import com.example.ui.viewmodel.PlayUiState
import com.example.ui.viewmodel.PlayViewModel
import com.example.ui.viewmodel.TimeControl
import com.example.ui.viewmodel.formatClock
import kotlin.random.Random

@Composable
fun PlayScreen(
    sessionVm: AppSessionViewModel,
    playVm: PlayViewModel,
    onOpenSettings: () -> Unit,
    onOpenAnalysis: (String) -> Unit
) {
    val profile by sessionVm.profile.collectAsStateWithLifecycle()
    val state by playVm.state.collectAsStateWithLifecycle()
    val activeEngine by sessionVm.selectedEngine.collectAsStateWithLifecycle()
    val engines by sessionVm.engines.collectAsStateWithLifecycle()
    val engineOpts by sessionVm.engineOptions.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showNewGameDialog by rememberSaveable { mutableStateOf(false) }
    var newGameInitialMode by rememberSaveable { mutableStateOf(PlayMode.VS_ENGINE) }
    var showExportDialog by rememberSaveable { mutableStateOf(false) }
    var showFenDialog by rememberSaveable { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    val savePgnLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-chess-pgn")
    ) { uri ->
        if (uri != null) {
            val ok = PgnFileHelper.writeTextToUri(context, uri, playVm.buildPgn(true))
            sessionVm.emitMessage(if (ok) "PGN file exported" else "Failed to write PGN file")
        }
    }

    LaunchedEffect(profile.displayName) {
        playVm.syncPlayerName(profile.displayName)
    }

    LaunchedEffect(showNewGameDialog) {
        if (showNewGameDialog) {
            sessionVm.rescanEngines(silent = true)
        }
    }

    val boardTheme = remember(profile.boardThemeId, profile.customLightHex, profile.customDarkHex, profile.customHighlightHex) {
        BoardThemes.resolve(
            id = profile.boardThemeId,
            customLightHex = profile.customLightHex ?: BoardThemes.DEFAULT_CUSTOM_LIGHT,
            customDarkHex = profile.customDarkHex ?: BoardThemes.DEFAULT_CUSTOM_DARK,
            customHighlightHex = profile.customHighlightHex ?: BoardThemes.DEFAULT_CUSTOM_HIGHLIGHT
        )
    }
    val pieceSet = remember(profile.pieceSetId) { PieceSetStyle.fromId(profile.pieceSetId) }

    val arrows = remember(state.analysisEnabled, state.liveEval.bestMoveUci, state.hintUci, profile.showBestMoveArrow) {
        val list = mutableListOf<BoardArrow>()
        if (state.analysisEnabled && profile.showBestMoveArrow) {
            uciToArrow(state.liveEval.bestMoveUci, EngineArrowColor)?.let { list.add(it) }
        }
        uciToArrow(state.hintUci, HintArrowColor)?.let { list.add(it) }
        list
    }

    val saveCurrentGame: (openAnalysis: Boolean) -> Unit = { openAnalysis ->
        val game = playVm.buildSavedGame(sessionVm.currentUserId)
        sessionVm.saveGame(game) { id ->
            if (openAnalysis) onOpenAnalysis(id)
        }
    }

    val engineSubtitle = when (state.mode) {
        PlayMode.VS_ENGINE -> "${activeEngine.name} · Lv ${engineOpts.skillLevel}"
        PlayMode.ENGINE_VS_ENGINE -> when {
            state.isGameOver -> "Engine vs Engine · Finished"
            state.engineMatchPaused -> "Engine vs Engine · Paused"
            else -> "Engine vs Engine · ${formatEngineMoveTime(state.engineMoveTimeMs)}"
        }
        else -> state.mode.label
    }

    @Composable
    fun HeaderBar(compact: Boolean, modifier: Modifier = Modifier) {
        PlayTopHeader(
            subtitle = engineSubtitle,
            compact = compact,
            isEngineMatch = state.mode == PlayMode.ENGINE_VS_ENGINE,
            canOfferOrResign = state.mode != PlayMode.ANALYSIS && !state.isGameOver,
            showMoreMenu = showMoreMenu,
            onToggleMoreMenu = { showMoreMenu = it },
            onOpenSettings = onOpenSettings,
            onNewGame = {
                newGameInitialMode = state.mode
                showNewGameDialog = true
            },
            onStartEngineMatch = {
                newGameInitialMode = PlayMode.ENGINE_VS_ENGINE
                showNewGameDialog = true
            },
            onSaveGame = { saveCurrentGame(false) },
            onExportPgn = { showExportDialog = true },
            onLoadFen = { showFenDialog = true },
            onSaveAndAnalyze = { saveCurrentGame(true) },
            onClaimDraw = { playVm.claimDraw() },
            onResign = { playVm.resign() },
            modifier = modifier
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isSideBySide = maxWidth >= 720.dp || (maxWidth > maxHeight && maxWidth >= 480.dp)
        val compactHeight = maxHeight < 500.dp

        if (isSideBySide) {
            val outerPadH = if (compactHeight) 6.dp else 10.dp
            val outerPadV = if (compactHeight) 2.dp else 6.dp
            val paneGap = if (compactHeight) 10.dp else 14.dp
            val evalBarSpace = if (profile.showEvalBar) 22.dp else 0.dp
            val minSidePane = if (compactHeight) {
                minOf(228.dp, maxWidth * 0.42f)
            } else {
                minOf(300.dp, maxWidth * 0.36f)
            }
            val maxBoardByHeight = (maxHeight - outerPadV * 2).coerceAtLeast(160.dp)
            val maxBoardByWidth = (maxWidth - outerPadH * 2 - paneGap - minSidePane - evalBarSpace).coerceAtLeast(160.dp)
            val boardSize = minOf(maxBoardByHeight, maxBoardByWidth, 760.dp)

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = outerPadH, vertical = outerPadV),
                horizontalArrangement = Arrangement.spacedBy(paneGap, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BoardAssembly(
                    state = state,
                    profile = profile,
                    boardTheme = boardTheme,
                    pieceSet = pieceSet,
                    arrows = arrows,
                    playVm = playVm,
                    boardSize = boardSize,
                    compact = compactHeight,
                    showPlayerStrips = false
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(if (compactHeight) 5.dp else 10.dp)
                ) {
                    HeaderBar(compact = compactHeight)
                    SideControlsPanel(
                        state = state,
                        profile = profile,
                        pieceSet = pieceSet,
                        playVm = playVm,
                        compact = compactHeight,
                        showPlayerStrips = true,
                        onNewGame = {
                            newGameInitialMode = state.mode
                            showNewGameDialog = true
                        },
                        onSaveAndAnalyze = { saveCurrentGame(true) }
                    )
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                HeaderBar(
                    compact = false,
                    modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 4.dp)
                )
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
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                MoveTape(
                                    state = state,
                                    figurine = profile.figurineNotation,
                                    onSelectPly = { playVm.stepTo(it) },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                                )

                                AnimatedVisibility(visible = state.analysisEnabled || state.detectedOpening != null) {
                                    EngineAndOpeningStrip(
                                        state = state,
                                        figurine = profile.figurineNotation,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                BoardAssembly(
                                    state = state,
                                    profile = profile,
                                    boardTheme = boardTheme,
                                    pieceSet = pieceSet,
                                    arrows = arrows,
                                    playVm = playVm,
                                    modifier = Modifier
                                        .widthIn(max = 680.dp)
                                        .fillMaxWidth()
                                        .padding(horizontal = 2.dp)
                                )

                                Spacer(Modifier.height(10.dp))

                                AnimatedVisibility(visible = state.isGameOver) {
                                    GameOverCard(
                                        state = state,
                                        onSaveAndAnalyze = { saveCurrentGame(true) },
                                        onNewGame = {
                                            newGameInitialMode = state.mode
                                            showNewGameDialog = true
                                        },
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }

                                TransportActionBar(
                                    state = state,
                                    playVm = playVm,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    state.pendingPromotion?.let { pending ->
        PromotionPickerDialog(
            color = pending.color,
            pieceSet = pieceSet,
            onSelect = { playVm.choosePromotion(it) },
            onDismiss = { playVm.dismissPromotion() }
        )
    }

    if (showNewGameDialog) {
        NewGameDialog(
            initialMode = newGameInitialMode,
            currentTime = state.timeControl,
            currentSkill = engineOpts.skillLevel,
            activeEngine = activeEngine,
            engines = engines,
            currentWhiteEngineId = state.whiteEngineId,
            currentBlackEngineId = state.blackEngineId,
            currentWhiteSkill = state.whiteEngineSkill,
            currentBlackSkill = state.blackEngineSkill,
            currentMoveTimeMs = state.engineMoveTimeMs,
            canStartFromCurrentPosition = !state.status.isOver &&
                (state.moves.isNotEmpty() || state.startFen != ChessPosition.START_FEN),
            pieceSet = pieceSet,
            onOpenEngines = {
                showNewGameDialog = false
                onOpenSettings()
            },
            onStartStandard = { mode, sideChoice, time, skill, event ->
                sessionVm.updateEngineOptions(engineOpts.copy(skillLevel = skill))
                val resolvedSide = when (sideChoice) {
                    0 -> PieceColor.WHITE
                    1 -> if (Random.nextBoolean()) PieceColor.WHITE else PieceColor.BLACK
                    else -> PieceColor.BLACK
                }
                playVm.startNewGame(
                    mode = mode,
                    humanSide = resolvedSide,
                    timeControl = time,
                    playerName = profile.displayName,
                    eventName = event.ifBlank { "Staunton Match" }
                )
                showNewGameDialog = false
            },
            onStartEngineMatch = { cfg ->
                playVm.startEngineMatch(
                    whiteEngine = cfg.whiteEngine,
                    blackEngine = cfg.blackEngine,
                    whiteSkill = cfg.whiteSkill,
                    blackSkill = cfg.blackSkill,
                    moveTimeMs = cfg.moveTimeMs,
                    timeControl = cfg.timeControl,
                    eventName = cfg.eventName,
                    fromCurrentPosition = cfg.fromCurrentPosition
                )
                showNewGameDialog = false
            },
            onDismiss = { showNewGameDialog = false }
        )
    }

    if (showExportDialog) {
        val pgn = remember(state.moves, state.result) { playVm.buildPgn(true) }
        val fen = state.position.toFen()
        PgnExportDialog(
            pgn = pgn,
            fen = fen,
            onCopyPgn = {
                PgnFileHelper.copyToClipboard(context, "Chess PGN", pgn)
                sessionVm.emitMessage("PGN copied to clipboard")
            },
            onCopyFen = {
                PgnFileHelper.copyToClipboard(context, "Chess FEN", fen)
                sessionVm.emitMessage("FEN copied to clipboard")
            },
            onSaveFile = {
                savePgnLauncher.launch("staunton_${state.whiteName}_vs_${state.blackName}.pgn".replace(" ", "_"))
            },
            onShare = {
                PgnFileHelper.sharePgnFile(context, "staunton_game.pgn", pgn)
            },
            onDismiss = { showExportDialog = false }
        )
    }

    if (showFenDialog) {
        LoadFenDialog(
            initialFen = state.position.toFen(),
            onLoad = { fen ->
                val ok = playVm.loadFromFen(fen, profile.displayName)
                if (ok) {
                    showFenDialog = false
                    sessionVm.emitMessage("Position loaded in Analysis mode")
                } else {
                    sessionVm.emitMessage("Invalid FEN string")
                }
            },
            onDismiss = { showFenDialog = false }
        )
    }
}

@Composable
private fun PlayTopHeader(
    subtitle: String,
    compact: Boolean,
    isEngineMatch: Boolean,
    canOfferOrResign: Boolean,
    showMoreMenu: Boolean,
    onToggleMoreMenu: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onNewGame: () -> Unit,
    onStartEngineMatch: () -> Unit,
    onSaveGame: () -> Unit,
    onExportPgn: () -> Unit,
    onLoadFen: () -> Unit,
    onSaveAndAnalyze: () -> Unit,
    onClaimDraw: () -> Unit,
    onResign: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(6.dp))
                .clickable { onOpenSettings() },
            verticalArrangement = Arrangement.Center
        ) {
            if (!compact) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Memory,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(if (compact) 14.dp else 13.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = subtitle,
                    style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium,
                    fontWeight = if (compact) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (compact) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        IconButton(
            onClick = onNewGame,
            modifier = Modifier.testTag("new_game_button")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.cd_new_game))
        }
        IconButton(
            onClick = onSaveGame,
            modifier = Modifier.testTag("save_game_button")
        ) {
            Icon(Icons.Rounded.BookmarkAdd, contentDescription = stringResource(R.string.cd_save_game))
        }
        IconButton(
            onClick = onExportPgn,
            modifier = Modifier.testTag("export_pgn_button")
        ) {
            Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.cd_export_pgn))
        }
        Box {
            IconButton(
                onClick = { onToggleMoreMenu(true) },
                modifier = Modifier.testTag("play_more_button")
            ) {
                Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.cd_more_options))
            }
            DropdownMenu(expanded = showMoreMenu, onDismissRequest = { onToggleMoreMenu(false) }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_engine_vs_engine)) },
                    leadingIcon = { Icon(Icons.Rounded.Memory, null) },
                    onClick = { onToggleMoreMenu(false); onStartEngineMatch() },
                    modifier = Modifier.testTag("menu_engine_vs_engine")
                )
                DropdownMenuItem(
                    text = { Text("Load FEN position") },
                    leadingIcon = { Icon(Icons.Rounded.Tune, null) },
                    onClick = { onToggleMoreMenu(false); onLoadFen() }
                )
                DropdownMenuItem(
                    text = { Text("Save & Run Engine Review") },
                    leadingIcon = { Icon(Icons.Rounded.Analytics, null) },
                    onClick = { onToggleMoreMenu(false); onSaveAndAnalyze() }
                )
                if (canOfferOrResign) {
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(
                                    if (isEngineMatch) R.string.action_adjudicate_draw else R.string.action_offer_draw
                                )
                            )
                        },
                        leadingIcon = { Icon(Icons.Rounded.Handshake, null) },
                        onClick = { onToggleMoreMenu(false); onClaimDraw() }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(
                                    if (isEngineMatch) R.string.action_adjudicate_resign else R.string.action_resign
                                )
                            )
                        },
                        leadingIcon = { Icon(Icons.Rounded.Flag, null) },
                        onClick = { onToggleMoreMenu(false); onResign() }
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.settings_title)) },
                    leadingIcon = { Icon(Icons.Rounded.Settings, null) },
                    onClick = { onToggleMoreMenu(false); onOpenSettings() }
                )
            }
        }
    }
}

@Composable
private fun BoardPlayerStrip(
    state: PlayUiState,
    isTop: Boolean,
    pieceSet: PieceSetStyle,
    compact: Boolean
) {
    val (whiteCaptured, blackCaptured, diff) = remember(state.position) { state.position.materialSummary() }
    val stripIsWhite = if (isTop) state.flipped else !state.flipped
    val name = if (stripIsWhite) state.whiteName else state.blackName
    val isTurn = (state.position.sideToMove == PieceColor.WHITE) == stripIsWhite && !state.isGameOver
    val thinking = state.engineThinking && isTurn
    val maxCapturedIcons = if (compact) 5 else 10
    val captured = (if (stripIsWhite) whiteCaptured else blackCaptured).take(maxCapturedIcons)

    PlayerStrip(
        name = name,
        isWhite = stripIsWhite,
        isTurn = isTurn,
        thinking = thinking,
        captured = captured,
        capturedColor = if (stripIsWhite) PieceColor.BLACK else PieceColor.WHITE,
        materialAdv = if (stripIsWhite) diff.coerceAtLeast(0) else (-diff).coerceAtLeast(0),
        clockMs = if (state.timeControl != TimeControl.UNLIMITED && state.mode != PlayMode.ANALYSIS) {
            if (stripIsWhite) state.whiteClockMs else state.blackClockMs
        } else null,
        pieceSet = pieceSet,
        compact = compact
    )
}

@Composable
private fun BoardAssembly(
    state: PlayUiState,
    profile: UserProfile,
    boardTheme: com.example.ui.theme.BoardThemeSpec,
    pieceSet: PieceSetStyle,
    arrows: List<BoardArrow>,
    playVm: PlayViewModel,
    modifier: Modifier = Modifier,
    boardSize: Dp? = null,
    compact: Boolean = false,
    showPlayerStrips: Boolean = true
) {
    val evalBarSpace = if (profile.showEvalBar) 22.dp else 0.dp

    val containerModifier = if (boardSize != null) {
        modifier.width(boardSize + evalBarSpace)
    } else {
        modifier
    }

    Column(modifier = containerModifier, verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)) {
        if (showPlayerStrips) {
            BoardPlayerStrip(state = state, isTop = true, pieceSet = pieceSet, compact = compact)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (boardSize != null) Modifier.height(boardSize) else Modifier.height(IntrinsicSize.Min)),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (profile.showEvalBar) {
                EvaluationBar(
                    evaluation = state.liveEval,
                    flipped = state.flipped,
                    modifier = Modifier.fillMaxHeight()
                )
            }
            ChessBoardView(
                position = state.position,
                boardTheme = boardTheme,
                pieceSet = pieceSet,
                flipped = state.flipped,
                interactive = !state.engineThinking && state.mode != PlayMode.ENGINE_VS_ENGINE,
                showCoordinates = profile.showCoordinates,
                showLegalMoves = profile.showLegalMoves,
                lastMove = state.lastMove,
                selectedSquare = state.selectedSquare,
                legalTargets = state.legalTargets,
                arrows = arrows,
                onSquareTap = { playVm.onSquareTap(it) },
                onDragStartSquare = { playVm.onDragStartSquare(it) },
                onDragMove = { from, to -> playVm.onDragMove(from, to) },
                modifier = if (boardSize != null) Modifier.size(boardSize) else Modifier.weight(1f)
            )
        }

        if (showPlayerStrips) {
            BoardPlayerStrip(state = state, isTop = false, pieceSet = pieceSet, compact = compact)
        }
    }
}

@Composable
private fun SideControlsPanel(
    state: PlayUiState,
    profile: UserProfile,
    pieceSet: PieceSetStyle,
    playVm: PlayViewModel,
    compact: Boolean,
    showPlayerStrips: Boolean,
    onNewGame: () -> Unit,
    onSaveAndAnalyze: () -> Unit
) {
    if (showPlayerStrips) {
        BoardPlayerStrip(state = state, isTop = true, pieceSet = pieceSet, compact = compact)
    }
    if (state.analysisEnabled || state.detectedOpening != null) {
        EngineAndOpeningStrip(state = state, figurine = profile.figurineNotation)
    }
    if (state.isGameOver) {
        GameOverCard(
            state = state,
            onSaveAndAnalyze = onSaveAndAnalyze,
            onNewGame = onNewGame,
            compact = compact
        )
    }
    if (compact) {
        MoveTape(
            state = state,
            figurine = profile.figurineNotation,
            onSelectPly = { playVm.stepTo(it) }
        )
    } else {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "Move History (${state.moves.size} plies)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                MoveTape(state = state, figurine = profile.figurineNotation, onSelectPly = { playVm.stepTo(it) })
            }
        }
    }
    TransportActionBar(state = state, playVm = playVm)
    if (showPlayerStrips) {
        BoardPlayerStrip(state = state, isTop = false, pieceSet = pieceSet, compact = compact)
    }
}

@Composable
private fun PlayerStrip(
    name: String,
    isWhite: Boolean,
    isTurn: Boolean,
    thinking: Boolean,
    captured: List<com.example.chess.PieceType>,
    capturedColor: PieceColor,
    materialAdv: Int,
    clockMs: Long?,
    pieceSet: PieceSetStyle,
    compact: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (compact) 2.dp else 8.dp, vertical = if (compact) 0.dp else 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(if (compact) 24.dp else 28.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (isWhite) BoardLightClassic else MaterialTheme.colorScheme.surfaceContainerHighest)
                .border(
                    width = if (isTurn) 1.5.dp else 1.dp,
                    color = if (isTurn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(4.dp)
                )
        ) {
            ChessPieceIcon(
                piece = Piece(if (isWhite) PieceColor.WHITE else PieceColor.BLACK, PieceType.KING),
                style = pieceSet,
                modifier = Modifier.size(if (compact) 19.dp else 22.dp)
            )
        }
        Spacer(Modifier.width(if (compact) 6.dp else 8.dp))
        Text(
            text = name,
            style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleSmall,
            fontWeight = if (isTurn) FontWeight.Bold else FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = if (compact) 110.dp else 150.dp)
        )
        Spacer(Modifier.width(if (compact) 6.dp else 8.dp))
        CapturedPiecesStrip(
            capturedTypes = captured,
            capturedColor = capturedColor,
            materialAdvantage = materialAdv,
            pieceSet = pieceSet,
            modifier = Modifier.weight(1f)
        )
        if (thinking) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(if (compact) 6.dp else 8.dp))
        }
        if (clockMs != null) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (isTurn) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = formatClock(clockMs),
                    style = ClockTextStyle,
                    color = if (isTurn) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(
                        horizontal = if (compact) 7.dp else 10.dp,
                        vertical = if (compact) 2.dp else 4.dp
                    )
                )
            }
        }
    }
}

@Composable
private fun MoveTape(
    state: PlayUiState,
    figurine: Boolean,
    onSelectPly: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    LaunchedEffect(state.viewPly, state.moves.size) {
        if (state.viewPly > 0) {
            listState.animateScrollToItem((state.viewPly - 1).coerceAtLeast(0))
        }
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
    ) {
        if (state.moves.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                Text(
                    text = statusLabel(state),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }
        } else {
            LazyRow(
                state = listState,
                contentPadding = PaddingValues(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(state.moves, key = { _, m -> m.ply }) { _, rec ->
                    val active = rec.ply == state.viewPly
                    val prefix = if (rec.byWhite) "${rec.fullMoveNumber}." else ""
                    val label = prefix + formatSanDisplay(rec.san, rec.byWhite, figurine)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectPly(rec.ply) }
                    ) {
                        Text(
                            text = label,
                            style = NotationTextStyle,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineAndOpeningStrip(
    state: PlayUiState,
    figurine: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            state.detectedOpening?.let { op ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = op.eco,
                        style = EvalTextStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = op.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (state.analysisEnabled) {
                val pvSan = remember(state.position, state.liveEval.pvUci, figurine) {
                    formatPvAsSan(state.position, state.liveEval.pvUci, figurine)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = state.liveEval.formatScore(),
                            style = EvalTextStyle,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "d${state.liveEval.depth}",
                        style = EvalTextStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = pvSan.ifBlank { "Calculating…" },
                        style = NotationTextStyle.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun TransportActionBar(
    state: PlayUiState,
    playVm: PlayViewModel,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
    ) {
        Column(modifier = Modifier.padding(vertical = 2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { playVm.stepTo(0) }, enabled = state.viewPly > 0) {
                    Icon(Icons.Rounded.FirstPage, contentDescription = stringResource(R.string.cd_step_first))
                }
                IconButton(onClick = { playVm.stepTo(state.viewPly - 1) }, enabled = state.viewPly > 0) {
                    Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = stringResource(R.string.cd_step_prev))
                }
                IconButton(onClick = { playVm.stepTo(state.viewPly + 1) }, enabled = state.viewPly < state.moves.size) {
                    Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = stringResource(R.string.cd_step_next))
                }
                IconButton(onClick = { playVm.stepTo(state.moves.size) }, enabled = state.viewPly < state.moves.size) {
                    Icon(Icons.AutoMirrored.Rounded.LastPage, contentDescription = stringResource(R.string.cd_step_last))
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconToggleButton(
                    checked = state.analysisEnabled,
                    onCheckedChange = { playVm.toggleAnalysis() },
                    modifier = Modifier.testTag("toggle_analysis_button")
                ) {
                    Icon(Icons.Rounded.Analytics, contentDescription = stringResource(R.string.cd_toggle_engine))
                }
                if (state.mode == PlayMode.ENGINE_VS_ENGINE) {
                    FilledTonalIconButton(
                        onClick = { playVm.toggleEngineMatchPaused() },
                        enabled = !state.isGameOver,
                        modifier = Modifier.testTag("engine_match_pause_button")
                    ) {
                        Icon(
                            imageVector = if (state.engineMatchPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = stringResource(
                                if (state.engineMatchPaused) R.string.cd_resume_engine_match else R.string.cd_pause_engine_match
                            )
                        )
                    }
                } else {
                    IconButton(
                        onClick = { playVm.requestHint() },
                        enabled = !state.status.isOver && !state.engineThinking,
                        modifier = Modifier.testTag("play_hint_button")
                    ) {
                        Icon(Icons.Rounded.Lightbulb, contentDescription = stringResource(R.string.cd_hint))
                    }
                }
                IconButton(
                    onClick = { playVm.undoMove() },
                    enabled = state.moves.isNotEmpty(),
                    modifier = Modifier.testTag("play_undo_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = stringResource(R.string.cd_undo_move))
                }
                IconButton(
                    onClick = { playVm.flipBoard() },
                    modifier = Modifier.testTag("flip_board_button")
                ) {
                    Icon(Icons.Rounded.SwapVert, contentDescription = stringResource(R.string.cd_flip_board))
                }
            }
        }
    }
}

@Composable
private fun GameOverCard(
    state: PlayUiState,
    onSaveAndAnalyze: () -> Unit,
    onNewGame: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        if (compact) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${state.result} · ${state.termination.ifBlank { "Game Over" }}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(
                        onClick = onSaveAndAnalyze,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            stringResource(R.string.action_analyze),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1
                        )
                    }
                    Button(
                        onClick = onNewGame,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Rematch", maxLines = 1)
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${state.result} · ${state.termination.ifBlank { "Game Over" }}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "${state.moves.size} half-moves played",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                }
                TextButton(onClick = onSaveAndAnalyze) {
                    Text(stringResource(R.string.action_analyze), color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Button(onClick = onNewGame) {
                    Text("Rematch")
                }
            }
        }
    }
}


@Composable
fun PgnExportDialog(
    pgn: String,
    fen: String,
    onCopyPgn: () -> Unit,
    onCopyFen: () -> Unit,
    onSaveFile: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_export_pgn), style = MaterialTheme.typography.headlineMedium) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp, max = 210.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                ) {
                    Text(
                        text = pgn,
                        style = NotationTextStyle.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onCopyPgn, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy PGN")
                    }
                    OutlinedButton(onClick = onCopyFen, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy FEN")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(onClick = onSaveFile, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Download, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save .pgn")
                    }
                    Button(onClick = onShare, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Share, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        }
    )
}

@Composable
private fun LoadFenDialog(
    initialFen: String,
    onLoad: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var fenText by remember { mutableStateOf(initialFen) }
    val valid = remember(fenText) { ChessPosition.fromFen(fenText) != null }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Load FEN Position", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = fenText,
                    onValueChange = { fenText = it },
                    label = { Text("FEN string") },
                    isError = !valid,
                    supportingText = { if (!valid) Text("Enter a valid 6-field FEN") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onLoad(fenText) }, enabled = valid) {
                Text("Load")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

private fun statusLabel(state: PlayUiState): String = when (state.status) {
    GameStatus.CHECK -> if (state.position.sideToMove == PieceColor.WHITE) "White in check" else "Black in check"
    GameStatus.CHECKMATE -> "Checkmate · ${state.result}"
    GameStatus.STALEMATE -> "Stalemate · Draw"
    GameStatus.DRAW_INSUFFICIENT_MATERIAL -> "Draw · Insufficient material"
    GameStatus.DRAW_FIFTY_MOVE -> "Draw · 50-move rule"
    GameStatus.DRAW_REPETITION -> "Draw · Threefold repetition"
    GameStatus.IN_PROGRESS -> if (state.position.sideToMove == PieceColor.WHITE) "White to move · tap or drag a piece" else "Black to move"
}

private fun uciToArrow(uci: String?, color: Color): BoardArrow? {
    if (uci == null || uci.length < 4) return null
    val from = Squares.fromAlgebraic(uci.substring(0, 2)) ?: return null
    val to = Squares.fromAlgebraic(uci.substring(2, 4)) ?: return null
    return BoardArrow(from, to, color)
}

private fun formatPvAsSan(startPos: ChessPosition, pvUci: List<String>, figurine: Boolean): String {
    if (pvUci.isEmpty()) return ""
    var pos = startPos
    val out = mutableListOf<String>()
    for (uci in pvUci.take(6)) {
        val move = pos.parseUciMove(uci) ?: break
        val byWhite = pos.sideToMove == PieceColor.WHITE
        val prefix = when {
            byWhite -> "${pos.fullMoveNumber}."
            out.isEmpty() -> "${pos.fullMoveNumber}..."
            else -> ""
        }
        val san = pos.moveToSan(move)
        out.add(prefix + formatSanDisplay(san, byWhite, figurine))
        pos = pos.makeMove(move)
    }
    return out.joinToString(" ")
}
