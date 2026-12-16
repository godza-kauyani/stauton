package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.chess.ChessMove
import com.example.chess.ChessPosition
import com.example.chess.ChessSound
import com.example.chess.EngineCoordinator
import com.example.chess.EngineEvaluation
import com.example.chess.GameStatus
import com.example.chess.MoveRecord
import com.example.chess.OpeningBook
import com.example.chess.OpeningLine
import com.example.chess.PgnCodec
import com.example.chess.PieceColor
import com.example.chess.PieceType
import com.example.chess.SoundPlayer
import com.example.data.SavedGame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class PlayMode(val label: String) {
    VS_ENGINE("vs Engine"),
    PASS_AND_PLAY("2 Players"),
    ANALYSIS("Analysis")
}

enum class TimeControl(val label: String, val initialMs: Long, val incrementMs: Long) {
    UNLIMITED("Unlimited", 0L, 0L),
    BLITZ_3_2("3 + 2", 3 * 60_000L, 2_000L),
    BLITZ_5_0("5 + 0", 5 * 60_000L, 0L),
    RAPID_10_0("10 + 0", 10 * 60_000L, 0L),
    RAPID_15_10("15 + 10", 15 * 60_000L, 10_000L)
}

data class PendingPromotion(val from: Int, val to: Int, val color: PieceColor)

data class PlayUiState(
    val startFen: String = ChessPosition.START_FEN,
    val moves: List<MoveRecord> = emptyList(),
    val viewPly: Int = 0, // 0 = startFen, N = after moves[N-1]
    val position: ChessPosition = ChessPosition.initial(),
    val status: GameStatus = GameStatus.IN_PROGRESS,
    val mode: PlayMode = PlayMode.VS_ENGINE,
    val humanSide: PieceColor = PieceColor.WHITE,
    val flipped: Boolean = false,
    val selectedSquare: Int? = null,
    val legalTargets: List<ChessMove> = emptyList(),
    val pendingPromotion: PendingPromotion? = null,
    val result: String = "*",
    val termination: String = "",
    val detectedOpening: OpeningLine? = null,
    val liveEval: EngineEvaluation = EngineEvaluation(),
    val analysisEnabled: Boolean = false,
    val engineThinking: Boolean = false,
    val hintUci: String? = null,
    val timeControl: TimeControl = TimeControl.UNLIMITED,
    val whiteClockMs: Long = 0L,
    val blackClockMs: Long = 0L,
    val whiteName: String = "Player",
    val blackName: String = "Staunton Classic",
    val eventName: String = "Staunton Match"
) {
    val isAtLatestPly: Boolean get() = viewPly == moves.size
    val isGameOver: Boolean get() = result != "*" || status.isOver
    val lastMove: Pair<Int, Int>?
        get() = if (viewPly > 0 && viewPly <= moves.size) {
            val m = moves[viewPly - 1].move
            m.from to m.to
        } else null
}

class PlayViewModel(
    private val engineCoordinator: EngineCoordinator
) : ViewModel() {

    private val _state = MutableStateFlow(PlayUiState())
    val state: StateFlow<PlayUiState> = _state.asStateFlow()

    private var engineJob: Job? = null
    private var analysisJob: Job? = null
    private var clockJob: Job? = null

    fun syncPlayerName(playerName: String) {
        val clean = playerName.ifBlank { "Player" }
        _state.update { s ->
            when {
                s.mode == PlayMode.VS_ENGINE && s.humanSide == PieceColor.WHITE -> s.copy(whiteName = clean)
                s.mode == PlayMode.VS_ENGINE && s.humanSide == PieceColor.BLACK -> s.copy(blackName = clean)
                else -> s
            }
        }
    }

    fun startNewGame(
        mode: PlayMode,
        humanSide: PieceColor,
        timeControl: TimeControl,
        playerName: String,
        startFen: String = ChessPosition.START_FEN,
        presetMovesSan: List<String> = emptyList(),
        eventName: String = "Staunton Match",
        whiteOverride: String? = null,
        blackOverride: String? = null
    ) {
        cancelJobs()
        val initialPos = ChessPosition.fromFen(startFen) ?: ChessPosition.initial()
        val records = mutableListOf<MoveRecord>()
        var cursor = initialPos
        for ((idx, sanToken) in presetMovesSan.withIndex()) {
            val move = cursor.parseSanMove(sanToken) ?: cursor.parseUciMove(sanToken) ?: break
            val san = cursor.moveToSan(move)
            val cap = cursor.capturedPieceFor(move)
            cursor = cursor.makeMove(move)
            records.add(MoveRecord(ply = idx + 1, move = move, san = san, fenAfter = cursor.toFen(), captured = cap))
        }

        val engineName = engineCoordinator.selectedEngine.value.name
        val cleanPlayer = playerName.ifBlank { "Player" }
        val wName = whiteOverride ?: when {
            mode == PlayMode.VS_ENGINE && humanSide == PieceColor.BLACK -> engineName
            mode == PlayMode.VS_ENGINE -> cleanPlayer
            else -> cleanPlayer
        }
        val bName = blackOverride ?: when {
            mode == PlayMode.VS_ENGINE && humanSide == PieceColor.WHITE -> engineName
            mode == PlayMode.VS_ENGINE -> cleanPlayer
            else -> "Black"
        }

        val opening = if (startFen == ChessPosition.START_FEN) OpeningBook.detectOpening(records.map { it.san }) else null
        val rep = countRepetitions(startFen, records, cursor.positionKey())
        val status = cursor.status(rep)

        _state.value = PlayUiState(
            startFen = startFen,
            moves = records,
            viewPly = records.size,
            position = cursor,
            status = status,
            mode = mode,
            humanSide = humanSide,
            flipped = mode == PlayMode.VS_ENGINE && humanSide == PieceColor.BLACK,
            detectedOpening = opening,
            analysisEnabled = mode == PlayMode.ANALYSIS,
            timeControl = timeControl,
            whiteClockMs = timeControl.initialMs,
            blackClockMs = timeControl.initialMs,
            whiteName = wName,
            blackName = bName,
            eventName = eventName,
            liveEval = EngineEvaluation(engineName = engineName)
        )

        maybeStartClock()
        if (mode == PlayMode.ANALYSIS) {
            triggerLiveAnalysis()
        } else {
            maybeTriggerEngineReply()
        }
    }

    fun loadFromFen(fen: String, playerName: String): Boolean {
        if (ChessPosition.fromFen(fen) == null) return false
        startNewGame(
            mode = PlayMode.ANALYSIS,
            humanSide = PieceColor.WHITE,
            timeControl = TimeControl.UNLIMITED,
            playerName = playerName,
            startFen = fen.trim(),
            eventName = "FEN Analysis"
        )
        return true
    }

    fun loadSavedGame(game: SavedGame, playerName: String) {
        val parsed = PgnCodec.parse(game.pgn).getOrNull() ?: return
        startNewGame(
            mode = PlayMode.ANALYSIS,
            humanSide = PieceColor.WHITE,
            timeControl = TimeControl.UNLIMITED,
            playerName = playerName,
            startFen = parsed.startFen,
            presetMovesSan = parsed.moves.map { it.san },
            eventName = game.eventName.ifBlank { "Archived Game" },
            whiteOverride = game.whiteName,
            blackOverride = game.blackName
        )
        _state.update { it.copy(result = game.result, termination = game.termination) }
    }

    fun onSquareTap(square: Int) {
        val s = _state.value
        if (!canHumanInteract(s)) return
        val selected = s.selectedSquare
        if (selected != null) {
            if (selected == square) {
                _state.update { it.copy(selectedSquare = null, legalTargets = emptyList()) }
                return
            }
            val matching = s.legalTargets.filter { it.to == square }
            if (matching.isNotEmpty()) {
                handleCandidateMoves(matching)
                return
            }
        }
        val piece = s.position.pieceAt(square)
        if (piece != null && piece.color == s.position.sideToMove) {
            val legal = s.position.generateLegalMoves(square)
            _state.update { it.copy(selectedSquare = square, legalTargets = legal) }
        } else {
            _state.update { it.copy(selectedSquare = null, legalTargets = emptyList()) }
        }
    }

    fun onDragStartSquare(square: Int) {
        val s = _state.value
        if (!canHumanInteract(s)) return
        val piece = s.position.pieceAt(square)
        if (piece != null && piece.color == s.position.sideToMove) {
            _state.update { it.copy(selectedSquare = square, legalTargets = s.position.generateLegalMoves(square)) }
        }
    }

    fun onDragMove(from: Int, to: Int) {
        val s = _state.value
        if (!canHumanInteract(s)) return
        val matching = s.position.generateLegalMoves(from).filter { it.to == to }
        if (matching.isNotEmpty()) {
            handleCandidateMoves(matching)
        } else {
            _state.update { it.copy(selectedSquare = null, legalTargets = emptyList()) }
        }
    }

    fun choosePromotion(type: PieceType) {
        val s = _state.value
        val pending = s.pendingPromotion ?: return
        val move = s.position.generateLegalMoves(pending.from)
            .firstOrNull { it.to == pending.to && it.promotion == type }
        _state.update { it.copy(pendingPromotion = null) }
        if (move != null) applyMove(move)
    }

    fun dismissPromotion() {
        _state.update { it.copy(pendingPromotion = null, selectedSquare = null, legalTargets = emptyList()) }
    }

    private fun handleCandidateMoves(matching: List<ChessMove>) {
        if (matching.size > 1 && matching.any { it.promotion != null }) {
            val first = matching[0]
            _state.update {
                it.copy(
                    pendingPromotion = PendingPromotion(first.from, first.to, it.position.sideToMove),
                    selectedSquare = null,
                    legalTargets = emptyList()
                )
            }
        } else {
            applyMove(matching[0])
        }
    }

    private fun canHumanInteract(s: PlayUiState): Boolean {
        if (s.engineThinking) return false
        if (s.mode == PlayMode.ANALYSIS) return !s.status.isOver
        if (s.isGameOver) return false
        if (!s.isAtLatestPly) return false
        if (s.mode == PlayMode.VS_ENGINE && s.position.sideToMove != s.humanSide) return false
        return true
    }

    private fun applyMove(move: ChessMove) {
        val s = _state.value
        val pos = s.position
        val san = pos.moveToSan(move)
        val captured = pos.capturedPieceFor(move)
        val mover = pos.sideToMove
        val nextPos = pos.makeMove(move)

        // Truncate future branch if stepping back in Analysis mode
        val baseMoves = if (s.viewPly < s.moves.size) s.moves.take(s.viewPly) else s.moves
        val record = MoveRecord(
            ply = baseMoves.size + 1,
            move = move,
            san = san,
            fenAfter = nextPos.toFen(),
            captured = captured
        )
        val updatedMoves = baseMoves + record
        val rep = countRepetitions(s.startFen, updatedMoves, nextPos.positionKey())
        val status = nextPos.status(rep)

        val (result, termination) = when (status) {
            GameStatus.CHECKMATE -> if (mover == PieceColor.WHITE) "1-0" to "Checkmate" else "0-1" to "Checkmate"
            GameStatus.STALEMATE -> "1/2-1/2" to "Stalemate"
            GameStatus.DRAW_INSUFFICIENT_MATERIAL -> "1/2-1/2" to "Insufficient material"
            GameStatus.DRAW_FIFTY_MOVE -> "1/2-1/2" to "50-move rule"
            GameStatus.DRAW_REPETITION -> "1/2-1/2" to "Threefold repetition"
            else -> "*" to ""
        }

        val sound = when {
            status == GameStatus.CHECKMATE -> ChessSound.SUCCESS
            status == GameStatus.CHECK -> ChessSound.CHECK
            move.castleKingside || move.castleQueenside -> ChessSound.CASTLE
            captured != null -> ChessSound.CAPTURE
            else -> ChessSound.MOVE
        }
        SoundPlayer.play(sound)

        val opening = if (s.startFen == ChessPosition.START_FEN) {
            OpeningBook.detectOpening(updatedMoves.map { it.san }) ?: s.detectedOpening
        } else null

        val nextWhiteMs = if (mover == PieceColor.WHITE && s.timeControl != TimeControl.UNLIMITED) {
            s.whiteClockMs + s.timeControl.incrementMs
        } else s.whiteClockMs
        val nextBlackMs = if (mover == PieceColor.BLACK && s.timeControl != TimeControl.UNLIMITED) {
            s.blackClockMs + s.timeControl.incrementMs
        } else s.blackClockMs

        _state.update {
            it.copy(
                moves = updatedMoves,
                viewPly = updatedMoves.size,
                position = nextPos,
                status = status,
                selectedSquare = null,
                legalTargets = emptyList(),
                pendingPromotion = null,
                hintUci = null,
                result = result,
                termination = termination,
                detectedOpening = opening,
                whiteClockMs = nextWhiteMs,
                blackClockMs = nextBlackMs
            )
        }

        if (status.isOver) {
            clockJob?.cancel()
            analysisJob?.cancel()
        } else {
            if (_state.value.analysisEnabled) triggerLiveAnalysis()
            maybeTriggerEngineReply()
        }
    }

    fun stepTo(ply: Int) {
        val s = _state.value
        val target = ply.coerceIn(0, s.moves.size)
        if (target == s.viewPly) return
        val fen = if (target == 0) s.startFen else s.moves[target - 1].fenAfter
        val pos = ChessPosition.fromFen(fen) ?: ChessPosition.initial()
        val rep = countRepetitions(s.startFen, s.moves.take(target), pos.positionKey())
        _state.update {
            it.copy(
                viewPly = target,
                position = pos,
                status = pos.status(rep),
                selectedSquare = null,
                legalTargets = emptyList(),
                hintUci = null
            )
        }
        if (_state.value.analysisEnabled) triggerLiveAnalysis()
    }

    fun undoMove() {
        val s = _state.value
        if (s.moves.isEmpty()) return
        engineJob?.cancel()
        engineCoordinator.stopCurrentSearch()
        val pliesToDrop = if (s.mode == PlayMode.VS_ENGINE && s.moves.size >= 2 && s.position.sideToMove == s.humanSide) 2 else 1
        val kept = s.moves.dropLast(pliesToDrop)
        val fen = if (kept.isEmpty()) s.startFen else kept.last().fenAfter
        val pos = ChessPosition.fromFen(fen) ?: ChessPosition.initial()
        _state.update {
            it.copy(
                moves = kept,
                viewPly = kept.size,
                position = pos,
                status = pos.status(1),
                selectedSquare = null,
                legalTargets = emptyList(),
                result = "*",
                termination = "",
                engineThinking = false,
                hintUci = null,
                detectedOpening = if (s.startFen == ChessPosition.START_FEN) OpeningBook.detectOpening(kept.map { m -> m.san }) else null
            )
        }
        if (_state.value.analysisEnabled) triggerLiveAnalysis()
    }

    fun flipBoard() {
        _state.update { it.copy(flipped = !it.flipped) }
    }

    fun toggleAnalysis() {
        val next = !_state.value.analysisEnabled
        _state.update { it.copy(analysisEnabled = next, hintUci = null) }
        if (next) triggerLiveAnalysis() else analysisJob?.cancel()
    }

    fun requestHint() {
        val s = _state.value
        if (s.engineThinking || s.status.isOver) return
        viewModelScope.launch {
            val eval = engineCoordinator.evaluateQuick(s.position, depth = 3)
            _state.update { it.copy(hintUci = eval.bestMoveUci, liveEval = eval) }
        }
    }

    fun resign() {
        val s = _state.value
        if (s.isGameOver || s.mode == PlayMode.ANALYSIS) return
        cancelJobs()
        val loser = if (s.mode == PlayMode.VS_ENGINE) s.humanSide else s.position.sideToMove
        val res = if (loser == PieceColor.WHITE) "0-1" else "1-0"
        _state.update { it.copy(result = res, termination = "Resignation", engineThinking = false) }
    }

    fun claimDraw() {
        val s = _state.value
        if (s.isGameOver || s.mode == PlayMode.ANALYSIS) return
        cancelJobs()
        _state.update { it.copy(result = "1/2-1/2", termination = "Agreed draw", engineThinking = false) }
    }

    fun buildPgn(includeEvals: Boolean = true): String {
        val s = _state.value
        val tags = linkedMapOf(
            "Event" to s.eventName,
            "Site" to "Staunton Android",
            "Date" to PgnCodec.todayPgnDate(),
            "Round" to "1",
            "White" to s.whiteName,
            "Black" to s.blackName
        )
        s.detectedOpening?.let {
            tags["ECO"] = it.eco
            tags["Opening"] = it.name
        }
        if (s.termination.isNotBlank()) tags["Termination"] = s.termination
        return PgnCodec.export(tags, s.moves, s.result, s.startFen, includeEvals)
    }

    fun buildSavedGame(userId: String): SavedGame {
        val s = _state.value
        val lastFen = s.moves.lastOrNull()?.fenAfter ?: s.startFen
        val playerSideStr = when {
            s.mode == PlayMode.VS_ENGINE && s.humanSide == PieceColor.WHITE -> "WHITE"
            s.mode == PlayMode.VS_ENGINE && s.humanSide == PieceColor.BLACK -> "BLACK"
            else -> "BOTH"
        }
        return SavedGame(
            userId = userId,
            whiteName = s.whiteName,
            blackName = s.blackName,
            eventName = s.eventName,
            siteName = "Staunton Android",
            datePlayed = PgnCodec.todayPgnDate(),
            result = s.result,
            termination = s.termination,
            ecoCode = s.detectedOpening?.eco ?: "",
            openingName = s.detectedOpening?.name ?: "",
            pgn = buildPgn(includeEvals = true),
            finalFen = lastFen,
            moveCount = s.moves.size.toLong(),
            engineName = if (s.mode == PlayMode.VS_ENGINE) engineCoordinator.selectedEngine.value.name else "",
            playerSide = playerSideStr,
            analyzed = false
        )
    }

    private fun maybeTriggerEngineReply() {
        val s = _state.value
        if (s.mode != PlayMode.VS_ENGINE || s.isGameOver || s.position.sideToMove == s.humanSide) return
        engineJob?.cancel()
        engineJob = viewModelScope.launch {
            _state.update { it.copy(engineThinking = true) }
            try {
                // Brief natural delay so user sees their own move land
                delay(180)
                val pos = _state.value.position
                val eval = engineCoordinator.search(pos) { info ->
                    _state.update { it.copy(liveEval = info) }
                }
                _state.update { it.copy(engineThinking = false, liveEval = eval) }
                val uci = eval.bestMoveUci ?: return@launch
                val move = _state.value.position.parseUciMove(uci) ?: return@launch
                if (_state.value.mode == PlayMode.VS_ENGINE && _state.value.position.sideToMove != _state.value.humanSide) {
                    applyMove(move)
                }
            } catch (e: CancellationException) {
                _state.update { it.copy(engineThinking = false) }
                throw e
            }
        }
    }

    private fun triggerLiveAnalysis() {
        analysisJob?.cancel()
        val s = _state.value
        if (s.status.isOver) return
        val targetPos = s.position
        val targetFen = targetPos.toFen()
        analysisJob = viewModelScope.launch {
            try {
                val eval = engineCoordinator.search(targetPos) { info ->
                    if (_state.value.position.toFen() == targetFen) {
                        _state.update { it.copy(liveEval = info) }
                    }
                }
                if (_state.value.position.toFen() == targetFen) {
                    _state.update { it.copy(liveEval = eval) }
                }
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    private fun maybeStartClock() {
        clockJob?.cancel()
        if (_state.value.timeControl == TimeControl.UNLIMITED || _state.value.mode == PlayMode.ANALYSIS) return
        clockJob = viewModelScope.launch {
            while (isActive) {
                delay(200)
                val s = _state.value
                if (s.isGameOver || s.moves.isEmpty()) continue
                if (s.position.sideToMove == PieceColor.WHITE) {
                    val next = (s.whiteClockMs - 200L).coerceAtLeast(0L)
                    if (next == 0L) {
                        engineJob?.cancel()
                        _state.update { it.copy(whiteClockMs = 0L, result = "0-1", termination = "Time forfeit", engineThinking = false) }
                        break
                    } else {
                        _state.update { it.copy(whiteClockMs = next) }
                    }
                } else {
                    val next = (s.blackClockMs - 200L).coerceAtLeast(0L)
                    if (next == 0L) {
                        engineJob?.cancel()
                        _state.update { it.copy(blackClockMs = 0L, result = "1-0", termination = "Time forfeit", engineThinking = false) }
                        break
                    } else {
                        _state.update { it.copy(blackClockMs = next) }
                    }
                }
            }
        }
    }

    private fun countRepetitions(startFen: String, moves: List<MoveRecord>, currentKey: String): Int {
        var count = 0
        val startKey = ChessPosition.fromFen(startFen)?.positionKey()
        if (startKey == currentKey) count++
        for (m in moves) {
            val parts = m.fenAfter.split(' ')
            if (parts.size >= 4 && parts.take(4).joinToString(" ") == currentKey) count++
        }
        return count
    }

    private fun cancelJobs() {
        engineJob?.cancel()
        analysisJob?.cancel()
        clockJob?.cancel()
        engineCoordinator.stopCurrentSearch()
    }

    override fun onCleared() {
        super.onCleared()
        cancelJobs()
    }
}

fun formatClock(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format("%d:%02d", mins, secs)
}
