package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.automirrored.rounded.LastPage
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.chess.ChessMove
import com.example.chess.ChessPosition
import com.example.chess.ChessSound
import com.example.chess.OpeningBook
import com.example.chess.OpeningLine
import com.example.chess.PieceColor
import com.example.chess.SoundPlayer
import com.example.ui.components.BoardArrow
import com.example.ui.components.ChessBoardView
import com.example.ui.components.OpeningStatsBar
import com.example.ui.theme.BoardThemes
import com.example.ui.theme.EvalTextStyle
import com.example.ui.theme.HintArrowColor
import com.example.ui.theme.MoveBestColor
import com.example.ui.theme.MoveBlunderColor
import com.example.ui.theme.NotationTextStyle
import com.example.ui.theme.PieceSetStyle
import com.example.ui.viewmodel.AppSessionViewModel
import kotlinx.coroutines.delay

@Composable
fun OpeningsScreen(
    sessionVm: AppSessionViewModel,
    onPlayFromLine: (OpeningLine, Int) -> Unit,
    onAnalyzeFromLine: (OpeningLine, Int) -> Unit
) {
    val profile by sessionVm.profile.collectAsStateWithLifecycle()
    var activeOpeningId by rememberSaveable { mutableStateOf<String?>(null) }
    val activeOpening = remember(activeOpeningId) {
        activeOpeningId?.let { id -> OpeningBook.lines.firstOrNull { it.id == id } }
    }

    if (activeOpening != null) {
        BackHandler { activeOpeningId = null }
        OpeningStudioView(
            opening = activeOpening,
            mastered = activeOpening.id in profile.masteredOpeningIds,
            sessionVm = sessionVm,
            onBack = { activeOpeningId = null },
            onPlayFromHere = { ply -> onPlayFromLine(activeOpening, ply) },
            onAnalyzeFromHere = { ply -> onAnalyzeFromLine(activeOpening, ply) }
        )
        return
    }

    var query by rememberSaveable { mutableStateOf("") }
    var selectedFamily by rememberSaveable { mutableStateOf("All") }

    val filtered = remember(query, selectedFamily) {
        OpeningBook.lines.filter { line ->
            val familyOk = selectedFamily == "All" || line.family == selectedFamily
            val q = query.trim().lowercase()
            val queryOk = q.isEmpty() ||
                line.name.lowercase().contains(q) ||
                line.eco.lowercase().contains(q) ||
                line.description.lowercase().contains(q)
            familyOk && queryOk
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useGrid = maxWidth >= 600.dp
        val compactHeight = maxHeight < 500.dp

        Column(modifier = Modifier.fillMaxSize()) {
            if (useGrid && compactHeight) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(0.9f)) {
                        Text(
                            text = stringResource(R.string.openings_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = "${OpeningBook.lines.size} ECO lines · ${profile.masteredOpeningIds.size} mastered",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(stringResource(R.string.openings_search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1.1f)
                            .testTag("openings_search_field")
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.openings_title),
                            style = MaterialTheme.typography.headlineLarge
                        )
                        Text(
                            text = "${OpeningBook.lines.size} curated ECO lines · ${profile.masteredOpeningIds.size} mastered",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.openings_search_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("openings_search_field")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = if (compactHeight) 4.dp else 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OpeningBook.families.forEach { fam ->
                    FilterChip(
                        selected = selectedFamily == fam,
                        onClick = { selectedFamily = fam },
                        label = { Text(fam) }
                    )
                }
            }

            if (useGrid) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 300.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    gridItems(filtered, key = { it.id }) { line ->
                        OpeningCard(
                            line = line,
                            mastered = line.id in profile.masteredOpeningIds,
                            onClick = { activeOpeningId = line.id }
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { line ->
                        OpeningCard(
                            line = line,
                            mastered = line.id in profile.masteredOpeningIds,
                            onClick = { activeOpeningId = line.id }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OpeningCard(
    line: OpeningLine,
    mastered: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("opening_card_${line.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = line.eco,
                        style = EvalTextStyle,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = line.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (mastered) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = stringResource(R.string.openings_mastered),
                        tint = MoveBestColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = if (line.side == PieceColor.WHITE) "White" else "Black",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = formatOpeningPreview(line.movesSan),
                style = NotationTextStyle.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = line.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(2.dp))
            OpeningStatsBar(line.whiteWinPct, line.drawPct, line.blackWinPct)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("W ${line.whiteWinPct}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("D ${line.drawPct}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("B ${line.blackWinPct}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun OpeningStudioView(
    opening: OpeningLine,
    mastered: Boolean,
    sessionVm: AppSessionViewModel,
    onBack: () -> Unit,
    onPlayFromHere: (Int) -> Unit,
    onAnalyzeFromHere: (Int) -> Unit
) {
    val profile by sessionVm.profile.collectAsStateWithLifecycle()
    val boardTheme = remember(profile.boardThemeId, profile.customLightHex, profile.customDarkHex, profile.customHighlightHex) {
        BoardThemes.resolve(
            profile.boardThemeId,
            profile.customLightHex ?: BoardThemes.DEFAULT_CUSTOM_LIGHT,
            profile.customDarkHex ?: BoardThemes.DEFAULT_CUSTOM_DARK,
            profile.customHighlightHex ?: BoardThemes.DEFAULT_CUSTOM_HIGHLIGHT
        )
    }
    val pieceSet = remember(profile.pieceSetId) { PieceSetStyle.fromId(profile.pieceSetId) }

    var drillMode by rememberSaveable(opening.id) { mutableStateOf(false) }
    var ply by rememberSaveable(opening.id) { mutableIntStateOf(0) }
    var selectedSq by remember(opening.id) { mutableStateOf<Int?>(null) }
    var legalTargets by remember(opening.id) { mutableStateOf<List<ChessMove>>(emptyList()) }
    var drillMessage by rememberSaveable(opening.id) { mutableStateOf<String?>(null) }
    var drillError by rememberSaveable(opening.id) { mutableStateOf(false) }
    var drillDone by rememberSaveable(opening.id) { mutableStateOf(false) }
    var showHintArrow by rememberSaveable(opening.id) { mutableStateOf(false) }

    val positionsAndMoves = remember(opening.id) {
        val list = mutableListOf(Pair<ChessPosition, ChessMove?>(ChessPosition.initial(), null))
        var cur = ChessPosition.initial()
        for (san in opening.movesSan) {
            val m = cur.parseSanMove(san) ?: break
            cur = cur.makeMove(m)
            list.add(cur to m)
        }
        list
    }
    val safePly = ply.coerceIn(0, positionsAndMoves.lastIndex)
    val currentPos = positionsAndMoves[safePly].first
    val lastMove = positionsAndMoves[safePly].second?.let { it.from to it.to }
    val nextExpectedMove = positionsAndMoves.getOrNull(safePly + 1)?.second
    val nextExpectedSan = opening.movesSan.getOrNull(safePly)

    // Auto-play opponent's book move in drill mode
    LaunchedEffect(drillMode, safePly, drillDone) {
        if (drillMode && !drillDone && safePly < opening.movesSan.size && currentPos.sideToMove != opening.side) {
            delay(320)
            ply = safePly + 1
            SoundPlayer.play(ChessSound.MOVE)
            if (safePly + 1 >= opening.movesSan.size) {
                drillDone = true
                drillMessage = "Line completed! Marked as mastered."
                drillError = false
                SoundPlayer.play(ChessSound.SUCCESS)
                sessionVm.markOpeningMastered(opening.id)
            }
        }
    }

    fun submitDrillMove(from: Int, to: Int) {
        val expected = nextExpectedMove ?: return
        if (from == expected.from && to == expected.to) {
            selectedSq = null
            legalTargets = emptyList()
            showHintArrow = false
            drillError = false
            ply = safePly + 1
            SoundPlayer.play(if (expected.capture) ChessSound.CAPTURE else ChessSound.MOVE)
            if (safePly + 1 >= opening.movesSan.size) {
                drillDone = true
                drillMessage = "Line completed! Marked as mastered."
                SoundPlayer.play(ChessSound.SUCCESS)
                sessionVm.markOpeningMastered(opening.id)
            } else {
                drillMessage = "Correct! ($nextExpectedSan)"
            }
        } else {
            selectedSq = null
            legalTargets = emptyList()
            drillError = true
            drillMessage = "Not the book move here — try again or tap Hint."
            SoundPlayer.play(ChessSound.ERROR)
        }
    }

    val arrows = remember(showHintArrow, nextExpectedMove) {
        if (showHintArrow && nextExpectedMove != null) {
            listOf(BoardArrow(nextExpectedMove.from, nextExpectedMove.to, HintArrowColor))
        } else emptyList()
    }

    val candidates = remember(safePly, opening.id) {
        OpeningBook.continuations(opening.movesSan.take(safePly), currentPos)
    }

    @Composable
    fun StudioHeader(compact: Boolean) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 0.dp else 4.dp, vertical = if (compact) 0.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("opening_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${opening.eco} · ${opening.name}",
                    style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Repertoire for ${if (opening.side == PieceColor.WHITE) "White" else "Black"}" +
                        if (mastered) " · Mastered" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (mastered) MoveBestColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    @Composable
    fun ModeToggleRow() {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilterChip(
                selected = !drillMode,
                onClick = { drillMode = false; drillMessage = null; showHintArrow = false },
                label = { Text(stringResource(R.string.openings_explore)) },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = drillMode,
                onClick = {
                    drillMode = true
                    ply = 0
                    drillDone = false
                    drillError = false
                    drillMessage = "Play the ${if (opening.side == PieceColor.WHITE) "White" else "Black"} moves from memory."
                    showHintArrow = false
                },
                label = { Text(stringResource(R.string.openings_drill)) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("opening_drill_tab")
            )
        }
    }

    @Composable
    fun StudioBoard(modifier: Modifier) {
        ChessBoardView(
            position = currentPos,
            boardTheme = boardTheme,
            pieceSet = pieceSet,
            flipped = opening.side == PieceColor.BLACK,
            interactive = drillMode && !drillDone && currentPos.sideToMove == opening.side,
            showCoordinates = profile.showCoordinates,
            showLegalMoves = profile.showLegalMoves,
            lastMove = lastMove,
            selectedSquare = selectedSq,
            legalTargets = legalTargets,
            arrows = arrows,
            onSquareTap = { sq ->
                if (!drillMode) return@ChessBoardView
                if (selectedSq != null) {
                    if (selectedSq == sq) {
                        selectedSq = null; legalTargets = emptyList(); return@ChessBoardView
                    }
                    if (legalTargets.any { it.to == sq }) {
                        submitDrillMove(selectedSq!!, sq); return@ChessBoardView
                    }
                }
                val p = currentPos.pieceAt(sq)
                if (p != null && p.color == opening.side) {
                    selectedSq = sq; legalTargets = currentPos.generateLegalMoves(sq)
                } else {
                    selectedSq = null; legalTargets = emptyList()
                }
            },
            onDragStartSquare = { sq ->
                val p = currentPos.pieceAt(sq)
                if (drillMode && p != null && p.color == opening.side) {
                    selectedSq = sq; legalTargets = currentPos.generateLegalMoves(sq)
                }
            },
            onDragMove = { from, to -> if (drillMode) submitDrillMove(from, to) },
            modifier = modifier
        )
    }

    @Composable
    fun StudioControls() {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {

            if (drillMode) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = when {
                        drillDone -> MoveBestColor.copy(alpha = 0.18f)
                        drillError -> MoveBlunderColor.copy(alpha = 0.16f)
                        else -> MaterialTheme.colorScheme.surfaceContainer
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = drillMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = when {
                                drillDone -> MoveBestColor
                                drillError -> MoveBlunderColor
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "$safePly/${opening.movesSan.size}",
                            style = EvalTextStyle,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(
                        onClick = { showHintArrow = true },
                        enabled = !drillDone,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Lightbulb, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_hint))
                    }
                    OutlinedButton(
                        onClick = {
                            ply = 0; drillDone = false; drillError = false; showHintArrow = false
                            drillMessage = "Play the ${if (opening.side == PieceColor.WHITE) "White" else "Black"} moves from memory."
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Restart")
                    }
                }
            } else {
                // Explore stepper
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                ) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        Text(
                            text = formatOpeningPreview(opening.movesSan),
                            style = NotationTextStyle.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { ply = 0 }, enabled = safePly > 0) {
                                Icon(Icons.Rounded.FirstPage, stringResource(R.string.cd_step_first))
                            }
                            IconButton(onClick = { ply = (safePly - 1).coerceAtLeast(0) }, enabled = safePly > 0) {
                                Icon(Icons.AutoMirrored.Rounded.NavigateBefore, stringResource(R.string.cd_step_prev))
                            }
                            Text(
                                text = "Ply $safePly / ${opening.movesSan.size}",
                                style = EvalTextStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                            IconButton(onClick = { ply = (safePly + 1).coerceAtMost(opening.movesSan.size) }, enabled = safePly < opening.movesSan.size) {
                                Icon(Icons.AutoMirrored.Rounded.NavigateNext, stringResource(R.string.cd_step_next))
                            }
                            IconButton(onClick = { ply = opening.movesSan.size }, enabled = safePly < opening.movesSan.size) {
                                Icon(Icons.AutoMirrored.Rounded.LastPage, stringResource(R.string.cd_step_last))
                            }
                        }
                    }
                }

                // Book Tree Candidates from current position
                if (candidates.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Book Continuations", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            candidates.forEach { cand ->
                                val isMainLine = cand.san.trimEnd('+', '#') == nextExpectedSan?.trimEnd('+', '#')
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(enabled = isMainLine) { ply = safePly + 1 }
                                        .padding(vertical = 4.dp)
                                ) {
                                    Text(
                                        text = cand.san,
                                        style = NotationTextStyle,
                                        fontWeight = if (isMainLine) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isMainLine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.width(58.dp)
                                    )
                                    Text(
                                        text = "${cand.lineCount} ${if (cand.lineCount == 1) "line" else "lines"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.width(56.dp)
                                    )
                                    OpeningStatsBar(cand.whiteWinPct, cand.drawPct, cand.blackWinPct, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                // Strategic Key Ideas
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Strategic Plan", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        Text(opening.description, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(2.dp))
                        opening.keyIdeas.forEach { idea ->
                            Text("• $idea", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { onAnalyzeFromHere(safePly) },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Analytics, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Analyze", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = { onPlayFromHere(safePly) },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("play_from_opening_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.action_play_from_here), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isSideBySide = maxWidth >= 720.dp || (maxWidth > maxHeight && maxWidth >= 480.dp)
        val compactHeight = maxHeight < 500.dp

        if (isSideBySide) {
            val outerPadH = if (compactHeight) 6.dp else 10.dp
            val outerPadV = if (compactHeight) 2.dp else 6.dp
            val paneGap = if (compactHeight) 10.dp else 14.dp
            val minSidePane = if (compactHeight) {
                minOf(260.dp, maxWidth * 0.43f)
            } else {
                minOf(300.dp, maxWidth * 0.38f)
            }
            val maxBoardByHeight = (maxHeight - outerPadV * 2).coerceAtLeast(180.dp)
            val maxBoardByWidth = (maxWidth - outerPadH * 2 - paneGap - minSidePane).coerceAtLeast(180.dp)
            val boardSize: Dp = minOf(maxBoardByHeight, maxBoardByWidth, 760.dp)

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = outerPadH, vertical = outerPadV),
                horizontalArrangement = Arrangement.spacedBy(paneGap, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioBoard(modifier = Modifier.size(boardSize))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioHeader(compact = compactHeight)
                    ModeToggleRow()
                    StudioControls()
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                StudioHeader(compact = false)
                Column(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp)) {
                        ModeToggleRow()
                    }
                    StudioBoard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp)
                    )
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StudioControls()
                    }
                }
            }
        }
    }
}

private fun formatOpeningPreview(sans: List<String>): String {
    val sb = StringBuilder()
    sans.forEachIndexed { i, san ->
        if (i > 0) sb.append(' ')
        if (i % 2 == 0) sb.append("${i / 2 + 1}. ")
        sb.append(san)
    }
    return sb.toString()
}
