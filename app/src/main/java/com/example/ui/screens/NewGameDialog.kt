package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.chess.BuiltInEngine
import com.example.chess.ChessEngineInfo
import com.example.chess.Piece
import com.example.chess.PieceColor
import com.example.chess.PieceType
import com.example.ui.components.ChessPieceIcon
import com.example.ui.theme.BoardLightClassic
import com.example.ui.theme.PieceSetStyle
import com.example.ui.viewmodel.PlayMode
import com.example.ui.viewmodel.TimeControl

internal data class EngineMatchConfig(
    val whiteEngine: ChessEngineInfo,
    val blackEngine: ChessEngineInfo,
    val whiteSkill: Int,
    val blackSkill: Int,
    val moveTimeMs: Int,
    val timeControl: TimeControl,
    val eventName: String,
    val fromCurrentPosition: Boolean
)

private val ENGINE_MOVE_TIME_PRESETS = listOf(
    250 to "0.25s",
    500 to "0.5s",
    1000 to "1s",
    2000 to "2s",
    3000 to "3s"
)

internal fun formatEngineMoveTime(ms: Int): String = when {
    ms >= 1000 && ms % 1000 == 0 -> "${ms / 1000}s/move"
    ms >= 1000 -> "${String.format(java.util.Locale.US, "%.1f", ms / 1000f)}s/move"
    else -> "${ms}ms/move"
}

@Composable
internal fun NewGameDialog(
    initialMode: PlayMode,
    currentTime: TimeControl,
    currentSkill: Int,
    activeEngine: ChessEngineInfo,
    engines: List<ChessEngineInfo>,
    currentWhiteEngineId: String,
    currentBlackEngineId: String,
    currentWhiteSkill: Int,
    currentBlackSkill: Int,
    currentMoveTimeMs: Int,
    canStartFromCurrentPosition: Boolean,
    pieceSet: PieceSetStyle,
    onOpenEngines: () -> Unit,
    onStartStandard: (PlayMode, Int, TimeControl, Int, String) -> Unit,
    onStartEngineMatch: (EngineMatchConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val availableEngines = remember(engines, activeEngine) {
        engines.ifEmpty { listOf(activeEngine) }
    }
    val defaultWhiteId = remember(availableEngines, currentWhiteEngineId, activeEngine) {
        availableEngines.firstOrNull { it.id == currentWhiteEngineId }?.id ?: activeEngine.id
    }
    val defaultBlackId = remember(availableEngines, currentBlackEngineId, defaultWhiteId) {
        val existing = availableEngines.firstOrNull { it.id == currentBlackEngineId }?.id
        if (existing != null && (existing != defaultWhiteId || availableEngines.size == 1)) {
            existing
        } else {
            availableEngines.firstOrNull { it.id != defaultWhiteId }?.id ?: defaultWhiteId
        }
    }

    var mode by rememberSaveable { mutableStateOf(initialMode) }
    var sideChoice by rememberSaveable { mutableIntStateOf(0) } // 0 White, 1 Random, 2 Black
    var time by rememberSaveable { mutableStateOf(currentTime) }
    var skill by rememberSaveable { mutableIntStateOf(currentSkill) }
    var whiteEngineId by rememberSaveable { mutableStateOf(defaultWhiteId) }
    var blackEngineId by rememberSaveable { mutableStateOf(defaultBlackId) }
    var whiteSkill by rememberSaveable { mutableIntStateOf(currentWhiteSkill) }
    var blackSkill by rememberSaveable { mutableIntStateOf(currentBlackSkill) }
    var moveTimeMs by rememberSaveable {
        val nearest = ENGINE_MOVE_TIME_PRESETS.minByOrNull { kotlin.math.abs(it.first - currentMoveTimeMs) }?.first ?: 500
        mutableIntStateOf(nearest)
    }
    var fromCurrentPosition by rememberSaveable { mutableStateOf(false) }
    var event by rememberSaveable {
        mutableStateOf(if (initialMode == PlayMode.ENGINE_VS_ENGINE) "Engine Match" else "Staunton Match")
    }

    val selectedWhiteEngine = availableEngines.firstOrNull { it.id == whiteEngineId }
        ?: availableEngines.firstOrNull()
        ?: BuiltInEngine.ENGINE_INFO
    val selectedBlackEngine = availableEngines.firstOrNull { it.id == blackEngineId }
        ?: availableEngines.firstOrNull()
        ?: BuiltInEngine.ENGINE_INFO

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (mode == PlayMode.ENGINE_VS_ENGINE) {
                    stringResource(R.string.action_engine_vs_engine)
                } else {
                    stringResource(R.string.action_new_game)
                },
                style = MaterialTheme.typography.headlineMedium
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Mode", style = MaterialTheme.typography.labelLarge)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    PlayMode.entries.forEach { m ->
                        FilterChip(
                            selected = mode == m,
                            onClick = {
                                val prevDefault = if (mode == PlayMode.ENGINE_VS_ENGINE) "Engine Match" else "Staunton Match"
                                val nextDefault = if (m == PlayMode.ENGINE_VS_ENGINE) "Engine Match" else "Staunton Match"
                                if (event.isBlank() || event == prevDefault) event = nextDefault
                                mode = m
                            },
                            label = { Text(m.label) },
                            modifier = Modifier.testTag("mode_chip_${m.name.lowercase()}")
                        )
                    }
                }

                when (mode) {
                    PlayMode.VS_ENGINE -> {
                        Text("Play as", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("White", "Random", "Black").forEachIndexed { idx, label ->
                                FilterChip(
                                    selected = sideChoice == idx,
                                    onClick = { sideChoice = idx },
                                    label = { Text(label) }
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Engine", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = activeEngine.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(onClick = onOpenEngines) { Text("Change") }
                        }

                        val approxElo = 700 + skill * 70
                        Text("Strength: Level $skill (~$approxElo Elo)", style = MaterialTheme.typography.labelLarge)
                        Slider(
                            value = skill.toFloat(),
                            onValueChange = { skill = it.toInt().coerceIn(1, 20) },
                            valueRange = 1f..20f,
                            steps = 18
                        )
                    }

                    PlayMode.ENGINE_VS_ENGINE -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Engines", style = MaterialTheme.typography.labelLarge)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        val tmpId = whiteEngineId
                                        whiteEngineId = blackEngineId
                                        blackEngineId = tmpId
                                        val tmpSkill = whiteSkill
                                        whiteSkill = blackSkill
                                        blackSkill = tmpSkill
                                    },
                                    modifier = Modifier.testTag("swap_engines_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SwapVert,
                                        contentDescription = stringResource(R.string.cd_swap_engines)
                                    )
                                }
                                TextButton(onClick = onOpenEngines) { Text("Manage") }
                            }
                        }

                        EngineSidePickerCard(
                            sideLabel = "White",
                            isWhite = true,
                            selectedEngine = selectedWhiteEngine,
                            engines = availableEngines,
                            skillLevel = whiteSkill,
                            pieceSet = pieceSet,
                            pickerTestTag = "white_engine_picker",
                            onSelectEngine = { whiteEngineId = it.id },
                            onSkillChange = { whiteSkill = it }
                        )

                        EngineSidePickerCard(
                            sideLabel = "Black",
                            isWhite = false,
                            selectedEngine = selectedBlackEngine,
                            engines = availableEngines,
                            skillLevel = blackSkill,
                            pieceSet = pieceSet,
                            pickerTestTag = "black_engine_picker",
                            onSelectEngine = { blackEngineId = it.id },
                            onSkillChange = { blackSkill = it }
                        )

                        if (availableEngines.size == 1) {
                            Text(
                                text = "Install additional OEX engine apps to match different engines, or run ${selectedWhiteEngine.name} against itself at different levels.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text("Think Time per Move", style = MaterialTheme.typography.labelLarge)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            ENGINE_MOVE_TIME_PRESETS.forEach { (ms, label) ->
                                FilterChip(
                                    selected = moveTimeMs == ms,
                                    onClick = { moveTimeMs = ms },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("move_time_chip_$ms")
                                )
                            }
                        }

                        if (canStartFromCurrentPosition) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text("Start from current position", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = "Continue from the board shown behind this dialog",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = fromCurrentPosition,
                                    onCheckedChange = { fromCurrentPosition = it },
                                    modifier = Modifier.testTag("eve_from_current_switch")
                                )
                            }
                        }
                    }

                    PlayMode.PASS_AND_PLAY, PlayMode.ANALYSIS -> Unit
                }

                if (mode != PlayMode.ANALYSIS) {
                    Text("Time Control", style = MaterialTheme.typography.labelLarge)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        TimeControl.entries.forEach { tc ->
                            FilterChip(
                                selected = time == tc,
                                onClick = { time = tc },
                                label = { Text(tc.label) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = event,
                    onValueChange = { event = it.take(100) },
                    label = { Text("Event label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (mode == PlayMode.ENGINE_VS_ENGINE) {
                        onStartEngineMatch(
                            EngineMatchConfig(
                                whiteEngine = selectedWhiteEngine,
                                blackEngine = selectedBlackEngine,
                                whiteSkill = whiteSkill,
                                blackSkill = blackSkill,
                                moveTimeMs = moveTimeMs,
                                timeControl = time,
                                eventName = event.ifBlank { "Engine Match" },
                                fromCurrentPosition = fromCurrentPosition && canStartFromCurrentPosition
                            )
                        )
                    } else {
                        onStartStandard(mode, sideChoice, time, skill, event)
                    }
                },
                modifier = Modifier.testTag("start_game_confirm_button")
            ) {
                Text(stringResource(R.string.action_start_game))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
private fun EngineSidePickerCard(
    sideLabel: String,
    isWhite: Boolean,
    selectedEngine: ChessEngineInfo,
    engines: List<ChessEngineInfo>,
    skillLevel: Int,
    pieceSet: PieceSetStyle,
    pickerTestTag: String,
    onSelectEngine: (ChessEngineInfo) -> Unit,
    onSkillChange: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Box {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { expanded = true }
                        .padding(horizontal = 4.dp)
                        .testTag(pickerTestTag)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isWhite) BoardLightClassic else MaterialTheme.colorScheme.surfaceContainerHighest)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                    ) {
                        ChessPieceIcon(
                            piece = Piece(if (isWhite) PieceColor.WHITE else PieceColor.BLACK, PieceType.KING),
                            style = pieceSet,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = sideLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = selectedEngine.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ArrowDropDown,
                        contentDescription = "Choose $sideLabel engine",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    engines.forEach { engine ->
                        val isSelected = engine.id == selectedEngine.id
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = engine.name,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (engine.builtIn) "Built-in" else engine.packageName ?: "OEX engine",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isSelected) Icons.Rounded.Check else Icons.Rounded.Memory,
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = {
                                expanded = false
                                onSelectEngine(engine)
                            }
                        )
                    }
                }
            }

            val approxElo = if (selectedEngine.builtIn) " (~${700 + skillLevel * 70} Elo)" else ""
            Text(
                text = "Strength: Level $skillLevel$approxElo",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp)
            )
            Slider(
                value = skillLevel.toFloat(),
                onValueChange = { onSkillChange(it.toInt().coerceIn(1, 20)) },
                valueRange = 1f..20f,
                steps = 18
            )
        }
    }
}
