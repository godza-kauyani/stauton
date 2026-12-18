package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.chess.ChessEngineInfo
import com.example.chess.EngineCoordinator
import com.example.chess.EngineOptions
import com.example.chess.SoundPlayer
import com.example.data.ChessRepository
import com.example.data.SavedGame
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.unwrapFirestoreFlowError
import com.example.ui.theme.AppAppearance
import com.example.ui.theme.BoardThemes
import com.example.ui.theme.PieceSetStyle
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private val Context.stauntonUiPrefs by preferencesDataStore(name = "staunton_ui_prefs")

class AppSessionViewModel(
    private val appContext: Context,
    private val repository: ChessRepository,
    val engineCoordinator: EngineCoordinator,
    val currentUserId: String,
    private val initialDisplayName: String
) : ViewModel() {

    private var migrationChecked = false
    private val migrationKey = booleanPreferencesKey("migrated_neo_green_v2_$currentUserId")

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _localProfile = MutableStateFlow(
        UserProfile(userId = currentUserId, displayName = initialDisplayName.ifBlank { "Player" })
    )
    val profile: StateFlow<UserProfile> = _localProfile.asStateFlow()

    val gamesState: StateFlow<UiState<List<SavedGame>>> = repository.observeGames(currentUserId)
        .map<List<SavedGame>, UiState<List<SavedGame>>> { UiState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreFlowError(error)
            Log.w(TAG, "Games stream error: ${root.message}")
            emit(UiState.Error(root.message ?: "Unable to sync saved games."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val engines: StateFlow<List<ChessEngineInfo>> = engineCoordinator.engines
    val selectedEngine: StateFlow<ChessEngineInfo> = engineCoordinator.selectedEngine
    val engineOptions: StateFlow<EngineOptions> = engineCoordinator.options
    val uciLog: StateFlow<List<String>> = engineCoordinator.uciLog
    val engineStatusNote: StateFlow<String?> = engineCoordinator.statusNote

    private val _scanningEngines = MutableStateFlow(false)
    val scanningEngines: StateFlow<Boolean> = _scanningEngines.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeUserProfile(currentUserId)
                .catch { error ->
                    val root = unwrapFirestoreFlowError(error)
                    Log.w(TAG, "Profile stream unavailable offline: ${root.message}")
                }
                .collect { remote ->
                    if (remote != null) {
                        val effective = maybeMigrateDefaultTheme(remote)
                        _localProfile.value = effective
                        SoundPlayer.enabled = effective.soundEnabled
                    }
                }
        }
        viewModelScope.launch {
            repository.ensureUserProfile(initialDisplayName.ifBlank { "Player" })
        }
        rescanEngines(silent = true)
    }

    private suspend fun maybeMigrateDefaultTheme(remote: UserProfile): UserProfile {
        if (migrationChecked) return remote
        migrationChecked = true
        return try {
            val prefs = appContext.stauntonUiPrefs.data.first()
            val alreadyDone = prefs[migrationKey] == true
            if (!alreadyDone) {
                appContext.stauntonUiPrefs.edit { it[migrationKey] = true }
                if (
                    remote.boardThemeId != BoardThemes.Tournament.id ||
                    remote.pieceSetId != PieceSetStyle.NEO.id ||
                    remote.appAppearance != AppAppearance.DARK.name
                ) {
                    val upgraded = remote.copy(
                        boardThemeId = BoardThemes.Tournament.id,
                        pieceSetId = PieceSetStyle.NEO.id,
                        appAppearance = AppAppearance.DARK.name
                    )
                    repository.updatePreferences(upgraded)
                    return upgraded
                }
            }
            remote
        } catch (e: Exception) {
            Log.w(TAG, "Theme migration check skipped: ${e.message}")
            remote
        }
    }

    fun emitMessage(text: String) {
        _messages.tryEmit(text)
    }

    fun rescanEngines(silent: Boolean = false) {
        viewModelScope.launch {
            _scanningEngines.value = true
            val found = engineCoordinator.scanEngines()
            _scanningEngines.value = false
            if (!silent) {
                val external = (found.size - 1).coerceAtLeast(0)
                emitMessage(
                    if (external == 0) "No external OEX engines detected."
                    else "Found $external local OEX engine${if (external == 1) "" else "s"}."
                )
            }
        }
    }

    fun selectEngine(engine: ChessEngineInfo) {
        engineCoordinator.selectEngine(engine)
        emitMessage("Active engine: ${engine.name}")
    }

    fun updateEngineOptions(options: EngineOptions) {
        engineCoordinator.updateOptions(options)
    }

    fun updatePreferences(transform: (UserProfile) -> UserProfile) {
        val updated = transform(profile.value)
        _localProfile.value = updated
        SoundPlayer.enabled = updated.soundEnabled
        viewModelScope.launch {
            val res = repository.updatePreferences(updated)
            if (res.isFailure) {
                emitMessage("Could not sync preferences right now.")
            }
        }
    }

    fun recordPuzzleOutcome(puzzleId: String, puzzleRating: Int, solved: Boolean, alreadyAttempted: Boolean) {
        if (alreadyAttempted) return
        val cur = profile.value
        val expected = 1.0 / (1.0 + Math.pow(10.0, (puzzleRating - cur.puzzleRating) / 400.0))
        val k = 28.0
        val delta = kotlin.math.round(k * ((if (solved) 1.0 else 0.0) - expected)).toLong()
        val newRating = (cur.puzzleRating + delta).coerceIn(400L, 3200L)
        val newStreak = if (solved) cur.puzzleStreak + 1L else 0L
        val newBest = maxOf(cur.bestPuzzleStreak, newStreak)
        val newSolved = if (solved) cur.puzzlesSolved + 1L else cur.puzzlesSolved
        val newAttempted = cur.puzzlesAttempted + 1L
        val newIds = if (solved) (cur.solvedPuzzleIds + puzzleId).distinct() else cur.solvedPuzzleIds

        _localProfile.value = cur.copy(
            puzzleRating = newRating,
            puzzleStreak = newStreak,
            bestPuzzleStreak = newBest,
            puzzlesSolved = newSolved,
            puzzlesAttempted = newAttempted,
            solvedPuzzleIds = newIds
        )
        viewModelScope.launch {
            repository.updatePuzzleStats(newRating, newStreak, newBest, newSolved, newAttempted, newIds)
        }
    }

    fun markOpeningMastered(openingId: String) {
        val cur = profile.value
        if (openingId in cur.masteredOpeningIds) return
        val updated = (cur.masteredOpeningIds + openingId).distinct()
        _localProfile.value = cur.copy(masteredOpeningIds = updated)
        viewModelScope.launch {
            val res = repository.updateMasteredOpenings(updated)
            if (res.isSuccess) emitMessage("Opening line mastered & synced!")
        }
    }

    fun saveGame(game: SavedGame, onSaved: (String) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.saveGame(game)
            res.onSuccess { id ->
                emitMessage("Saved to cloud archive")
                onSaved(id)
            }.onFailure { err ->
                emitMessage(err.localizedMessage ?: "Failed to save game")
            }
        }
    }

    fun updateGameAnalysis(
        gameId: String,
        whiteAccuracy: Double,
        blackAccuracy: Double,
        evalsCp: List<Long>,
        annotatedPgn: String
    ) {
        viewModelScope.launch {
            val res = repository.updateGameAnalysis(gameId, whiteAccuracy, blackAccuracy, evalsCp, annotatedPgn)
            res.onSuccess {
                emitMessage("Analysis saved to cloud")
            }.onFailure {
                emitMessage("Could not save analysis")
            }
        }
    }

    fun updateGameNotes(gameId: String, notes: String) {
        viewModelScope.launch {
            val res = repository.updateGameNotes(gameId, notes)
            res.onSuccess { emitMessage("Notes saved") }
                .onFailure { emitMessage("Could not save notes") }
        }
    }

    fun deleteGame(gameId: String) {
        viewModelScope.launch {
            val res = repository.deleteGame(gameId)
            res.onSuccess { emitMessage("Game removed from archive") }
                .onFailure { emitMessage("Could not delete game") }
        }
    }

    override fun onCleared() {
        super.onCleared()
        engineCoordinator.shutdown()
    }

    private companion object {
        const val TAG = "AppSessionVM"
    }
}
