package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.chess.OpeningBook
import com.example.chess.PgnCodec
import com.example.data.PgnFileHelper
import com.example.data.SavedGame
import com.example.data.UiState
import com.example.ui.theme.EvalTextStyle
import com.example.ui.theme.MoveBestColor
import com.example.ui.theme.MoveBlunderColor
import com.example.ui.theme.MoveInaccuracyColor
import com.example.ui.viewmodel.AppSessionViewModel
import java.util.Locale

private val ARCHIVE_FILTERS = listOf("All", "Wins", "Draws", "Losses", "Analyzed")

@Composable
fun ArchiveScreen(
    sessionVm: AppSessionViewModel,
    onOpenAnalysis: (String) -> Unit,
    onLoadOnBoard: (SavedGame) -> Unit
) {
    val gamesState by sessionVm.gamesState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("All") }
    var showImportDialog by rememberSaveable { mutableStateOf(false) }
    var exportTarget by remember { mutableStateOf<SavedGame?>(null) }
    var deleteTarget by remember { mutableStateOf<SavedGame?>(null) }

    fun importPgnText(raw: String) {
        val parsed = PgnCodec.parse(raw).getOrElse { err ->
            sessionVm.emitMessage(err.localizedMessage ?: "Invalid PGN format")
            return
        }
        val detected = OpeningBook.detectOpening(parsed.moves.map { it.san })
        val lastFen = parsed.moves.lastOrNull()?.fenAfter ?: parsed.startFen
        val game = SavedGame(
            userId = sessionVm.currentUserId,
            whiteName = parsed.tags["White"] ?: "White",
            blackName = parsed.tags["Black"] ?: "Black",
            eventName = parsed.tags["Event"] ?: "Imported PGN",
            siteName = parsed.tags["Site"] ?: "Imported",
            datePlayed = parsed.tags["Date"] ?: PgnCodec.todayPgnDate(),
            result = parsed.result,
            termination = parsed.tags["Termination"] ?: "",
            ecoCode = parsed.tags["ECO"] ?: detected?.eco ?: "",
            openingName = parsed.tags["Opening"] ?: detected?.name ?: "",
            pgn = raw.trim().take(50000),
            finalFen = lastFen,
            moveCount = parsed.moves.size.toLong(),
            playerSide = "BOTH",
            analyzed = false
        )
        sessionVm.saveGame(game) {
            showImportDialog = false
        }
    }

    val openPgnFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val content = PgnFileHelper.readTextFromUri(context, uri)
            if (content != null) importPgnText(content)
            else sessionVm.emitMessage("Could not read selected file")
        }
    }

    val savePgnFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-chess-pgn")
    ) { uri ->
        val target = exportTarget
        if (uri != null && target != null) {
            val ok = PgnFileHelper.writeTextToUri(context, uri, target.pgn)
            sessionVm.emitMessage(if (ok) "PGN file saved" else "Could not save PGN file")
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
                        .padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(0.75f)) {
                        Text(
                            text = stringResource(R.string.archive_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CloudDone, null, tint = MoveBestColor, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Synced to account",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(stringResource(R.string.archive_search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1.1f)
                            .testTag("archive_search_field")
                    )
                    FilledTonalButton(
                        onClick = { showImportDialog = true },
                        modifier = Modifier.testTag("import_pgn_button")
                    ) {
                        Icon(Icons.Rounded.UploadFile, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import", maxLines = 1)
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.archive_title),
                            style = MaterialTheme.typography.headlineLarge
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CloudDone, null, tint = MoveBestColor, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Synced privately to your account",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    FilledTonalButton(
                        onClick = { showImportDialog = true },
                        modifier = Modifier.testTag("import_pgn_button")
                    ) {
                        Icon(Icons.Rounded.UploadFile, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import")
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.archive_search_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("archive_search_field")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = if (compactHeight) 4.dp else 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ARCHIVE_FILTERS.forEach { f ->
                    FilterChip(
                        selected = filter == f,
                        onClick = { filter = f },
                        label = { Text(f) }
                    )
                }
            }

        when (val s = gamesState) {
            is UiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            is UiState.Error -> {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = s.message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }
            }
            is UiState.Success -> {
                val filtered = remember(s.data, query, filter) {
                    val q = query.trim().lowercase()
                    s.data.filter { g ->
                        val fOk = when (filter) {
                            "Wins" -> (g.playerSide == "WHITE" && g.result == "1-0") || (g.playerSide == "BLACK" && g.result == "0-1")
                            "Losses" -> (g.playerSide == "WHITE" && g.result == "0-1") || (g.playerSide == "BLACK" && g.result == "1-0")
                            "Draws" -> g.result == "1/2-1/2"
                            "Analyzed" -> g.analyzed
                            else -> true
                        }
                        val qOk = q.isEmpty() ||
                            g.whiteName.lowercase().contains(q) ||
                            g.blackName.lowercase().contains(q) ||
                            g.openingName.lowercase().contains(q) ||
                            g.eventName.lowercase().contains(q) ||
                            g.ecoCode.lowercase().contains(q)
                        fOk && qOk
                    }
                }

                if (filtered.isEmpty()) {
                    EmptyArchiveState(
                        hasSearch = query.isNotBlank() || filter != "All",
                        onImport = { showImportDialog = true }
                    )
                } else if (useGrid) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 320.dp),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        gridItems(filtered, key = { it.id }) { game ->
                            SavedGameCard(
                                game = game,
                                onAnalyze = { onOpenAnalysis(game.id) },
                                onLoad = { onLoadOnBoard(game) },
                                onExport = { exportTarget = game },
                                onDelete = { deleteTarget = game }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filtered, key = { it.id }) { game ->
                            SavedGameCard(
                                game = game,
                                onAnalyze = { onOpenAnalysis(game.id) },
                                onLoad = { onLoadOnBoard(game) },
                                onExport = { exportTarget = game },
                                onDelete = { deleteTarget = game }
                            )
                        }
                    }
                }
            }
        }
        }
    }

    if (showImportDialog) {
        ImportPgnDialog(
            onImportText = ::importPgnText,
            onPickFile = { openPgnFileLauncher.launch(arrayOf("*/*")) },
            onDismiss = { showImportDialog = false }
        )
    }

    exportTarget?.let { game ->
        PgnExportDialog(
            pgn = game.pgn,
            fen = game.finalFen,
            onCopyPgn = {
                PgnFileHelper.copyToClipboard(context, "Chess PGN", game.pgn)
                sessionVm.emitMessage("PGN copied to clipboard")
            },
            onCopyFen = {
                PgnFileHelper.copyToClipboard(context, "Chess FEN", game.finalFen)
                sessionVm.emitMessage("FEN copied to clipboard")
            },
            onSaveFile = {
                savePgnFileLauncher.launch("${game.whiteName}_vs_${game.blackName}.pgn".replace(" ", "_"))
            },
            onShare = {
                PgnFileHelper.sharePgnFile(context, "${game.whiteName}_vs_${game.blackName}.pgn", game.pgn)
            },
            onDismiss = { exportTarget = null }
        )
    }

    deleteTarget?.let { game ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete game?") },
            text = { Text("Remove ${game.whiteName} vs ${game.blackName} from your cloud archive?") },
            confirmButton = {
                Button(onClick = {
                    sessionVm.deleteGame(game.id)
                    deleteTarget = null
                }) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

@Composable
private fun SavedGameCard(
    game: SavedGame,
    onAnalyze: () -> Unit,
    onLoad: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    val resultColor = when {
        (game.playerSide == "WHITE" && game.result == "1-0") || (game.playerSide == "BLACK" && game.result == "0-1") -> MoveBestColor
        (game.playerSide == "WHITE" && game.result == "0-1") || (game.playerSide == "BLACK" && game.result == "1-0") -> MoveBlunderColor
        game.result == "1/2-1/2" -> MoveInaccuracyColor
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onAnalyze)
            .testTag("saved_game_card_${game.id}")
    ) {
        Column(modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${game.whiteName} vs ${game.blackName}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = buildList {
                        if (game.ecoCode.isNotBlank()) add(game.ecoCode)
                        if (game.openingName.isNotBlank()) add(game.openingName)
                        if (isEmpty() && game.eventName.isNotBlank()) add(game.eventName)
                    }.joinToString(" · ")
                    Text(
                        text = subtitle.ifBlank { "Casual Game" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = resultColor.copy(alpha = 0.16f),
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    Text(
                        text = game.result,
                        style = EvalTextStyle,
                        color = resultColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "${game.moveCount} plies · ${game.datePlayed.ifBlank { "Recent" }}" +
                        if (game.analyzed && game.whiteAccuracy != null) {
                            String.format(Locale.US, " · %.0f%% / %.0f%%", game.whiteAccuracy, game.blackAccuracy ?: 0.0)
                        } else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (game.analyzed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(onClick = onAnalyze) {
                    Icon(Icons.Rounded.Analytics, contentDescription = "Analyze game", modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onLoad) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Open on board", modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onExport) {
                    Icon(Icons.Rounded.Share, contentDescription = "Export PGN", modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete game", modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun EmptyArchiveState(hasSearch: Boolean, onImport: () -> Unit) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val horizontal = maxWidth >= 520.dp && maxHeight < 340.dp
        if (horizontal) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_empty_games_1797410215968),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(110.dp)
                        .clip(RoundedCornerShape(55.dp))
                )
                Column(modifier = Modifier.widthIn(max = 360.dp)) {
                    Text(
                        text = if (hasSearch) "No matching games" else stringResource(R.string.empty_archive_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (hasSearch) "Try a different player name, ECO code, or filter." else stringResource(R.string.empty_archive_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!hasSearch) {
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = onImport) {
                            Icon(Icons.Rounded.UploadFile, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.action_import_pgn))
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_empty_games_1797410215968),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(150.dp)
                        .clip(RoundedCornerShape(75.dp))
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    text = if (hasSearch) "No matching games" else stringResource(R.string.empty_archive_title),
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (hasSearch) "Try a different player name, ECO code, or filter." else stringResource(R.string.empty_archive_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 360.dp)
                )
                if (!hasSearch) {
                    Spacer(Modifier.height(18.dp))
                    Button(onClick = onImport) {
                        Icon(Icons.Rounded.UploadFile, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_import_pgn))
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportPgnDialog(
    onImportText: (String) -> Unit,
    onPickFile: () -> Unit,
    onDismiss: () -> Unit
) {
    var pgnText by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_import_pgn), style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(onClick = onPickFile, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.FileOpen, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Choose .pgn file from device")
                }
                OutlinedTextField(
                    value = pgnText,
                    onValueChange = { pgnText = it },
                    label = { Text("Or paste PGN notation") },
                    placeholder = { Text("1. e4 e5 2. Nf3 Nc6 3. Bb5 a6") },
                    minLines = 3,
                    maxLines = 7,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onImportText(pgnText) },
                enabled = pgnText.isNotBlank(),
                modifier = Modifier.testTag("confirm_import_pgn_button")
            ) {
                Text("Import")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}
