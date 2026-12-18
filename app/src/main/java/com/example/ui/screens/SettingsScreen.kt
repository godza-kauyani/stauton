package com.example.ui.screens

import android.app.Activity
import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.chess.ChessEngineInfo
import com.example.chess.ChessPosition
import com.example.chess.Piece
import com.example.chess.PieceColor
import com.example.chess.PieceType
import com.example.data.PgnFileHelper
import com.example.data.UiState
import com.example.data.signOutGoogle
import com.example.ui.components.ChessBoardView
import com.example.ui.components.ChessPieceIcon
import com.example.ui.theme.AppAppearance
import com.example.ui.theme.BoardThemeSpec
import com.example.ui.theme.BoardThemes
import com.example.ui.theme.MoveBestColor
import com.example.ui.theme.NotationTextStyle
import com.example.ui.theme.PieceSetStyle
import com.example.ui.viewmodel.AppSessionViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun SettingsScreen(
    sessionVm: AppSessionViewModel,
    onBack: () -> Unit,
    onSignedOut: () -> Unit
) {
    val profile by sessionVm.profile.collectAsStateWithLifecycle()
    val engines by sessionVm.engines.collectAsStateWithLifecycle()
    val selectedEngine by sessionVm.selectedEngine.collectAsStateWithLifecycle()
    val engineOpts by sessionVm.engineOptions.collectAsStateWithLifecycle()
    val scanning by sessionVm.scanningEngines.collectAsStateWithLifecycle()
    val statusNote by sessionVm.engineStatusNote.collectAsStateWithLifecycle()
    val uciLog by sessionVm.uciLog.collectAsStateWithLifecycle()
    val gamesState by sessionVm.gamesState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var showUciConsole by remember { mutableStateOf(false) }
    var nameDraft by remember(profile.displayName) { mutableStateOf(profile.displayName) }
    var pendingLicenseEngine by remember { mutableStateOf<ChessEngineInfo?>(null) }

    val licenseLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val pending = pendingLicenseEngine
        pendingLicenseEngine = null
        if (pending != null) {
            if (result.resultCode == Activity.RESULT_OK) {
                sessionVm.selectEngine(pending)
            } else {
                sessionVm.emitMessage("License check cancelled for ${pending.name}.")
            }
        }
    }

    val onPickEngine: (ChessEngineInfo) -> Unit = { engine ->
        val licenseIntent = if (engine.id != selectedEngine.id) engine.oexEngine?.createLicenseCheckIntent() else null
        if (licenseIntent != null) {
            try {
                pendingLicenseEngine = engine
                licenseLauncher.launch(licenseIntent)
            } catch (_: ActivityNotFoundException) {
                pendingLicenseEngine = null
                sessionVm.emitMessage("License verification activity unavailable for ${engine.name}.")
            }
        } else {
            sessionVm.selectEngine(engine)
        }
    }

    LaunchedEffect(Unit) {
        sessionVm.rescanEngines(silent = true)
    }

    val customLight = profile.customLightHex ?: BoardThemes.DEFAULT_CUSTOM_LIGHT
    val customDark = profile.customDarkHex ?: BoardThemes.DEFAULT_CUSTOM_DARK
    val customHighlight = profile.customHighlightHex ?: BoardThemes.DEFAULT_CUSTOM_HIGHLIGHT
    val activeBoardTheme = remember(profile.boardThemeId, customLight, customDark, customHighlight) {
        BoardThemes.resolve(profile.boardThemeId, customLight, customDark, customHighlight)
    }
    val activePieceSet = remember(profile.pieceSetId) { PieceSetStyle.fromId(profile.pieceSetId) }
    val previewPosition = remember {
        ChessPosition.fromFen("r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/5N2/PPPP1PPP/RNBQ1RK1 b kq - 5 4")!!
    }

    val exportAllLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-chess-pgn")
    ) { uri ->
        val games = (gamesState as? UiState.Success)?.data.orEmpty()
        if (uri != null && games.isNotEmpty()) {
            val combined = games.joinToString("\n\n") { it.pgn.trim() } + "\n"
            val ok = PgnFileHelper.writeTextToUri(context, uri, combined)
            sessionVm.emitMessage(if (ok) "Exported ${games.size} games" else "Failed to export archive")
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back))
            }
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // --- 1. Chess Engines (OEX & Built-In) ---
                SectionCard(title = stringResource(R.string.settings_engines)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Open Exchange (OEX) · ChessEngineSupportLibrary",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            maxLines = 2
                        )
                        FilledTonalButton(
                            onClick = { sessionVm.rescanEngines(silent = false) },
                            enabled = !scanning,
                            modifier = Modifier.testTag("rescan_engines_button")
                        ) {
                            if (scanning) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Rescan")
                        }
                    }

                    if (statusNote != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = statusNote!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    engines.forEach { engine ->
                        val chosen = engine.id == selectedEngine.id
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (chosen) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else Color.Transparent)
                                .clickable { onPickEngine(engine) }
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                                .testTag("engine_option_${engine.id}")
                        ) {
                            RadioButton(selected = chosen, onClick = { onPickEngine(engine) })
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = engine.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (!engine.builtIn) {
                                        Spacer(Modifier.width(6.dp))
                                        Surface(shape = RoundedCornerShape(5.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                                            Text(
                                                "OEX",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                            )
                                        }
                                        engine.targetAbi?.takeIf { it.isNotBlank() }?.let { abi ->
                                            Spacer(Modifier.width(4.dp))
                                            Surface(shape = RoundedCornerShape(5.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                                                Text(
                                                    abi,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        if (engine.oexEngine?.requiresLicenseCheck() == true) {
                                            Spacer(Modifier.width(4.dp))
                                            Surface(shape = RoundedCornerShape(5.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
                                                Text(
                                                    "License",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                val subtitle = if (engine.builtIn) {
                                    engine.author
                                } else {
                                    buildString {
                                        append(engine.packageName ?: "Local OEX")
                                        if (engine.version.isNotBlank()) append(" · ${engine.version}")
                                    }
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Rounded.Memory, null, tint = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                        }
                    }

                    if (engines.size <= 1) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(stringResource(R.string.empty_oex_title), style = MaterialTheme.typography.labelLarge)
                                Text(
                                    stringResource(R.string.empty_oex_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    SliderRow(
                        label = "Skill Level",
                        valueText = "${engineOpts.skillLevel} / 20",
                        value = engineOpts.skillLevel.toFloat(),
                        range = 1f..20f,
                        onValueChange = { sessionVm.updateEngineOptions(engineOpts.copy(skillLevel = it.toInt())) }
                    )
                    SliderRow(
                        label = "Search Depth",
                        valueText = if (engineOpts.searchDepth <= 0) "Auto (time)" else "Depth ${engineOpts.searchDepth}",
                        value = engineOpts.searchDepth.toFloat().coerceIn(0f, 24f),
                        range = 0f..24f,
                        onValueChange = { sessionVm.updateEngineOptions(engineOpts.copy(searchDepth = it.toInt())) }
                    )
                    SliderRow(
                        label = "Think Time",
                        valueText = "${engineOpts.moveTimeMs} ms",
                        value = engineOpts.moveTimeMs.toFloat(),
                        range = 200f..3000f,
                        onValueChange = { sessionVm.updateEngineOptions(engineOpts.copy(moveTimeMs = (it.toInt() / 50) * 50)) }
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Threads", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(64.dp))
                        listOf(1, 2, 4).forEach { t ->
                            FilterChip(
                                selected = engineOpts.threads == t,
                                onClick = { sessionVm.updateEngineOptions(engineOpts.copy(threads = t)) },
                                label = { Text("$t") }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Hash", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(64.dp))
                        listOf(16, 32, 64, 128).forEach { mb ->
                            FilterChip(
                                selected = engineOpts.hashMb == mb,
                                onClick = { sessionVm.updateEngineOptions(engineOpts.copy(hashMb = mb)) },
                                label = { Text("${mb}MB") }
                            )
                        }
                    }

                    // Collapsible UCI log
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showUciConsole = !showUciConsole }
                            .padding(vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.Terminal, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("UCI Console Log (${uciLog.size})", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        Icon(if (showUciConsole) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
                    }
                    AnimatedVisibility(visible = showUciConsole) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                        ) {
                            Text(
                                text = if (uciLog.isEmpty()) "No UCI traffic yet." else uciLog.takeLast(40).joinToString("\n"),
                                style = NotationTextStyle.copy(fontSize = 10.sp, lineHeight = 14.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .verticalScroll(rememberScrollState())
                                    .padding(8.dp)
                            )
                        }
                    }
                }

                // --- 2. Live Preview & Board Theme ---
                SectionCard(title = stringResource(R.string.settings_board_theme)) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        ChessBoardView(
                            position = previewPosition,
                            boardTheme = activeBoardTheme,
                            pieceSet = activePieceSet,
                            interactive = false,
                            showCoordinates = profile.showCoordinates,
                            lastMove = 52 to 36,
                            modifier = Modifier.size(210.dp)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BoardThemes.presets.forEach { theme ->
                            BoardThemeSwatch(
                                spec = theme,
                                selected = profile.boardThemeId == theme.id,
                                onClick = {
                                    sessionVm.updatePreferences { it.copy(boardThemeId = theme.id) }
                                }
                            )
                        }
                        BoardThemeSwatch(
                            spec = BoardThemes.custom(customLight, customDark, customHighlight),
                            selected = profile.boardThemeId == BoardThemes.CUSTOM_ID,
                            onClick = {
                                sessionVm.updatePreferences {
                                    it.copy(
                                        boardThemeId = BoardThemes.CUSTOM_ID,
                                        customLightHex = customLight,
                                        customDarkHex = customDark,
                                        customHighlightHex = customHighlight
                                    )
                                }
                            }
                        )
                    }

                    AnimatedVisibility(visible = profile.boardThemeId == BoardThemes.CUSTOM_ID) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ColorSwatchRow("Light squares", BoardThemes.lightSwatches, customLight) { hex ->
                                sessionVm.updatePreferences { it.copy(customLightHex = hex) }
                            }
                            ColorSwatchRow("Dark squares", BoardThemes.darkSwatches, customDark) { hex ->
                                sessionVm.updatePreferences { it.copy(customDarkHex = hex) }
                            }
                            ColorSwatchRow("Move highlight", BoardThemes.highlightSwatches, customHighlight) { hex ->
                                sessionVm.updatePreferences { it.copy(customHighlightHex = hex) }
                            }
                        }
                    }
                }

                // --- 3. Piece Sets ---
                SectionCard(title = stringResource(R.string.settings_piece_set)) {
                    val sampleTypes = listOf(PieceType.KING, PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT, PieceType.PAWN)
                    PieceSetStyle.entries.forEach { style ->
                        val selected = activePieceSet == style
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { sessionVm.updatePreferences { it.copy(pieceSetId = style.id) } }
                                .testTag("piece_set_${style.id}")
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(style.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text(style.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (selected) {
                                        Icon(Icons.Rounded.Check, "Selected", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                val previewPieces = sampleTypes.map { Piece(PieceColor.WHITE, it) } +
                                    sampleTypes.take(3).map { Piece(PieceColor.BLACK, it) }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(4.dp))
                                        .border(1.dp, activeBoardTheme.frameColor, RoundedCornerShape(4.dp))
                                ) {
                                    previewPieces.forEachIndexed { idx, piece ->
                                        val sqColor = if (idx % 2 == 0) activeBoardTheme.darkSquare else activeBoardTheme.lightSquare
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .weight(1f)
                                                .background(sqColor)
                                                .padding(vertical = 4.dp)
                                        ) {
                                            ChessPieceIcon(piece, style, Modifier.size(30.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // --- 4. Board & Notation Preferences ---
                SectionCard(title = stringResource(R.string.settings_preferences)) {
                    Text("App Theme", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppAppearance.entries.forEach { app ->
                            FilterChip(
                                selected = profile.appearanceEnum() == app,
                                onClick = { sessionVm.updatePreferences { it.copy(appAppearance = app.name) } },
                                label = { Text(app.label) }
                            )
                        }
                    }

                    ToggleRow("Show board coordinates", profile.showCoordinates) { v ->
                        sessionVm.updatePreferences { it.copy(showCoordinates = v) }
                    }
                    ToggleRow("Show legal move indicators", profile.showLegalMoves) { v ->
                        sessionVm.updatePreferences { it.copy(showLegalMoves = v) }
                    }
                    ToggleRow("Show evaluation bar", profile.showEvalBar) { v ->
                        sessionVm.updatePreferences { it.copy(showEvalBar = v) }
                    }
                    ToggleRow("Show engine best-move arrow", profile.showBestMoveArrow) { v ->
                        sessionVm.updatePreferences { it.copy(showBestMoveArrow = v) }
                    }
                    ToggleRow("Figurine notation (♘f3)", profile.figurineNotation) { v ->
                        sessionVm.updatePreferences { it.copy(figurineNotation = v) }
                    }
                    ToggleRow("Move sound effects", profile.soundEnabled) { v ->
                        sessionVm.updatePreferences { it.copy(soundEnabled = v) }
                    }
                }

                // --- 5. Cloud Sync & Account ---
                SectionCard(title = stringResource(R.string.settings_account)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CloudDone, null, tint = MoveBestColor)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = Firebase.auth.currentUser?.email ?: "Signed in with Google",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Games, puzzle rating, openings & preferences sync automatically",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = nameDraft,
                            onValueChange = { nameDraft = it.take(100) },
                            label = { Text("Display name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val clean = nameDraft.trim().ifBlank { "Player" }
                                sessionVm.updatePreferences { it.copy(displayName = clean) }
                                sessionVm.emitMessage("Display name updated")
                            },
                            enabled = nameDraft.trim() != profile.displayName
                        ) {
                            Text(stringResource(R.string.action_save))
                        }
                    }

                    val gameCount = (gamesState as? UiState.Success)?.data?.size ?: 0
                    OutlinedButton(
                        onClick = { exportAllLauncher.launch("staunton_archive.pgn") },
                        enabled = gameCount > 0,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Export All Games ($gameCount) as .pgn")
                    }

                    OutlinedButton(
                        onClick = {
                            signOutGoogle(credentialManager, scope) {
                                onSignedOut()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_sign_out))
                    }
                }

                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(valueText, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun BoardThemeSwatch(spec: BoardThemeSpec, selected: Boolean, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(4.dp)
            .testTag("board_theme_${spec.id}")
    ) {
        Column(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(10.dp))
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(10.dp)
                )
        ) {
            Row(Modifier.weight(1f)) {
                Box(Modifier.weight(1f).fillMaxSize().background(spec.lightSquare))
                Box(Modifier.weight(1f).fillMaxSize().background(spec.darkSquare))
            }
            Row(Modifier.weight(1f)) {
                Box(Modifier.weight(1f).fillMaxSize().background(spec.darkSquare))
                Box(Modifier.weight(1f).fillMaxSize().background(spec.lightSquare))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = spec.name,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ColorSwatchRow(label: String, swatches: List<Long>, selectedHex: Long, onSelect: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            swatches.forEach { hex ->
                val active = hex == selectedHex
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(hex.toInt()))
                        .border(
                            width = if (active) 3.dp else 1.dp,
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            shape = CircleShape
                        )
                        .clickable { onSelect(hex) }
                ) {
                    if (active) {
                        Icon(Icons.Rounded.Check, "Selected", tint = Color.Black.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}
