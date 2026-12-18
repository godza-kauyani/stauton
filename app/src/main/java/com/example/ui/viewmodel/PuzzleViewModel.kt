package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.chess.ChessPuzzle
import com.example.chess.LichessPuzzleParser
import com.example.chess.PuzzleDifficulty
import com.example.data.DbDownloadProgress
import com.example.data.LichessDbPack
import com.example.data.LichessPuzzleRepository
import com.example.data.LocalDbMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PuzzleUiState(
    val queue: List<ChessPuzzle> = emptyList(),
    val currentPuzzleId: String? = null,
    val selectedTheme: String = "mix",
    val difficulty: PuzzleDifficulty = PuzzleDifficulty.NORMAL,
    val initializing: Boolean = true,
    val querying: Boolean = false,
    val totalDbCount: Int = 0,
    val dbSizeBytes: Long = 0L,
    val metadata: LocalDbMetadata = LocalDbMetadata(),
    val download: DbDownloadProgress = DbDownloadProgress(),
    val localSolvedIds: Set<String> = emptySet(),
    val lookupError: String? = null
)

class PuzzleViewModel(
    private val repository: LichessPuzzleRepository,
    private val userId: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(PuzzleUiState())
    val uiState: StateFlow<PuzzleUiState> = _uiState.asStateFlow()

    private var initialized = false
    private var queryJob: Job? = null
    private var transferJob: Job? = null
    private var lastRating = 1200

    init {
        viewModelScope.launch {
            repository.totalCount.collect { count ->
                val size = if (count > 0) repository.getDatabaseSizeBytes() else 0L
                val shouldAutoLoad = initialized && count > 0 && _uiState.value.queue.isEmpty() && !_uiState.value.querying && _uiState.value.download.active
                _uiState.update { it.copy(totalDbCount = count, dbSizeBytes = size) }
                if (shouldAutoLoad) {
                    loadOfflineQueue(userRating = lastRating, keepCurrent = false)
                }
            }
        }
        viewModelScope.launch {
            repository.metadata.collect { meta ->
                _uiState.update { it.copy(metadata = meta) }
            }
        }
        viewModelScope.launch {
            repository.downloadProgress.collect { progress ->
                _uiState.update { it.copy(download = progress) }
            }
        }
        viewModelScope.launch {
            repository.observeSolvedIds(userId).collect { ids ->
                _uiState.update { it.copy(localSolvedIds = ids.toSet()) }
            }
        }
    }

    fun ensureInitialized(userRating: Int, cloudSolvedIds: List<String>) {
        lastRating = userRating
        if (cloudSolvedIds.isNotEmpty()) {
            syncCloudSolvedIds(cloudSolvedIds)
        }
        if (initialized) return
        initialized = true

        viewModelScope.launch {
            repository.migrateLegacyCsvCacheIfNeeded()
            val count = repository.getTotalCountOnce()
            val size = if (count > 0) repository.getDatabaseSizeBytes() else 0L
            _uiState.update { it.copy(totalDbCount = count, dbSizeBytes = size, initializing = false) }
            if (count > 0) {
                loadOfflineQueue(userRating = userRating, keepCurrent = false)
            } else {
                // First run with empty local database: immediately download the compact starter pack
                startDownload(LichessDbPack.STARTER)
            }
        }
    }

    fun syncCloudSolvedIds(ids: List<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.seedSolvedIds(userId, ids)
        }
    }

    fun recordSolvedLocally(puzzleId: String) {
        _uiState.update { it.copy(localSolvedIds = it.localSolvedIds + puzzleId) }
        viewModelScope.launch {
            repository.markSolvedLocally(userId, puzzleId)
        }
    }

    fun selectTheme(themeKey: String, userRating: Int) {
        lastRating = userRating
        if (_uiState.value.selectedTheme == themeKey && _uiState.value.queue.isNotEmpty()) return
        _uiState.update { it.copy(selectedTheme = themeKey) }
        if (_uiState.value.totalDbCount > 0) {
            loadOfflineQueue(userRating = userRating, keepCurrent = false)
        }
    }

    fun selectDifficulty(difficulty: PuzzleDifficulty, userRating: Int) {
        lastRating = userRating
        if (_uiState.value.difficulty == difficulty) return
        _uiState.update { it.copy(difficulty = difficulty) }
        if (_uiState.value.totalDbCount > 0 && _uiState.value.selectedTheme != "daily") {
            loadOfflineQueue(userRating = userRating, keepCurrent = false)
        }
    }

    fun selectPuzzle(puzzleId: String) {
        _uiState.update { it.copy(currentPuzzleId = puzzleId) }
    }

    fun shuffleOfflineBatch(userRating: Int) {
        lastRating = userRating
        if (_uiState.value.totalDbCount == 0) return
        loadOfflineQueue(userRating = userRating, keepCurrent = false)
    }

    fun advanceNext(userRating: Int) {
        lastRating = userRating
        val st = _uiState.value
        if (st.totalDbCount == 0) return
        if (st.selectedTheme == "daily") {
            selectTheme("mix", userRating)
            return
        }
        val q = st.queue
        if (q.isEmpty()) {
            loadOfflineQueue(userRating = userRating, keepCurrent = false)
            return
        }
        val idx = q.indexOfFirst { it.id == st.currentPuzzleId }.coerceAtLeast(0)
        val nextIdx = idx + 1
        if (nextIdx >= q.size) {
            loadOfflineQueue(userRating = userRating, keepCurrent = false)
        } else {
            _uiState.update { it.copy(currentPuzzleId = q[nextIdx].id) }
            if (q.size - 1 - nextIdx <= 3 && !st.querying) {
                appendMoreOffline(userRating)
            }
        }
    }

    fun lookupOfflineById(rawInput: String, onFound: () -> Unit) {
        _uiState.update { it.copy(lookupError = null) }
        viewModelScope.launch {
            repository.findOfflineById(rawInput).fold(
                onSuccess = { puzzle ->
                    _uiState.update { st ->
                        val updated = listOf(puzzle) + st.queue.filterNot { it.id == puzzle.id }
                        st.copy(
                            queue = updated,
                            currentPuzzleId = puzzle.id,
                            selectedTheme = "mix",
                            lookupError = null
                        )
                    }
                    onFound()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(lookupError = err.message ?: "Puzzle not found in local database.")
                    }
                }
            )
        }
    }

    fun clearLookupError() {
        _uiState.update { it.copy(lookupError = null) }
    }

    fun startDownload(pack: LichessDbPack, onMessage: (String) -> Unit = {}) {
        if (transferJob?.isActive == true) {
            repository.cancelActiveDownload()
            transferJob?.cancel()
        }
        repository.clearDownloadError()
        transferJob = viewModelScope.launch {
            try {
                val result = repository.downloadOfficialDatabase(pack)
                result.onSuccess { total ->
                    val size = repository.getDatabaseSizeBytes()
                    _uiState.update { it.copy(totalDbCount = total, dbSizeBytes = size) }
                    if (_uiState.value.queue.isEmpty() && total > 0) {
                        loadOfflineQueue(userRating = lastRating, keepCurrent = false)
                    }
                    onMessage(
                        "Saved ${LichessPuzzleParser.formatCount(total)} Lichess puzzles offline (${LichessPuzzleParser.formatBytes(size)})."
                    )
                }.onFailure { err ->
                    val total = repository.getTotalCountOnce()
                    if (total > 0 && _uiState.value.queue.isEmpty()) {
                        loadOfflineQueue(userRating = lastRating, keepCurrent = false)
                    }
                    onMessage(err.message ?: "Download did not complete.")
                }
            } catch (_: CancellationException) {
                val total = repository.getTotalCountOnce()
                val size = if (total > 0) repository.getDatabaseSizeBytes() else 0L
                _uiState.update { it.copy(totalDbCount = total, dbSizeBytes = size) }
                if (total > 0 && _uiState.value.queue.isEmpty()) {
                    loadOfflineQueue(userRating = lastRating, keepCurrent = false)
                }
            }
        }
    }

    fun cancelTransfer(onMessage: (String) -> Unit = {}) {
        repository.cancelActiveDownload()
        transferJob?.cancel()
        transferJob = null
        viewModelScope.launch {
            val total = repository.getTotalCountOnce()
            val size = if (total > 0) repository.getDatabaseSizeBytes() else 0L
            _uiState.update { it.copy(totalDbCount = total, dbSizeBytes = size) }
            if (total > 0) {
                onMessage("Stopped. ${LichessPuzzleParser.formatCount(total)} puzzles kept offline.")
            } else {
                onMessage("Download cancelled.")
            }
        }
    }

    fun importFile(uri: Uri, onMessage: (String) -> Unit) {
        if (transferJob?.isActive == true) {
            repository.cancelActiveDownload()
            transferJob?.cancel()
        }
        repository.clearDownloadError()
        transferJob = viewModelScope.launch {
            try {
                repository.importFromFileUri(uri).fold(
                    onSuccess = { added ->
                        val total = repository.getTotalCountOnce()
                        val size = repository.getDatabaseSizeBytes()
                        _uiState.update { it.copy(totalDbCount = total, dbSizeBytes = size) }
                        loadOfflineQueue(userRating = lastRating, keepCurrent = false)
                        onMessage(
                            "Imported ${LichessPuzzleParser.formatCount(added)} new puzzles (${LichessPuzzleParser.formatCount(total)} stored offline)."
                        )
                    },
                    onFailure = { err ->
                        onMessage(err.message ?: "Could not import file.")
                    }
                )
            } catch (_: CancellationException) {
                val total = repository.getTotalCountOnce()
                _uiState.update { it.copy(totalDbCount = total) }
            }
        }
    }

    fun clearLocalDatabase(onMessage: (String) -> Unit) {
        transferJob?.cancel()
        transferJob = null
        queryJob?.cancel()
        viewModelScope.launch {
            repository.clearLocalDatabase()
            _uiState.update {
                it.copy(
                    queue = emptyList(),
                    currentPuzzleId = null,
                    totalDbCount = 0,
                    dbSizeBytes = 0L,
                    lookupError = null
                )
            }
            onMessage("Removed local Lichess puzzle database.")
        }
    }

    private fun loadOfflineQueue(userRating: Int, keepCurrent: Boolean) {
        queryJob?.cancel()
        val theme = _uiState.value.selectedTheme
        val diff = _uiState.value.difficulty
        _uiState.update { it.copy(querying = true) }
        queryJob = viewModelScope.launch {
            val batch = repository.loadOfflineBatch(
                userId = userId,
                themeKey = theme,
                userRating = userRating,
                difficulty = diff,
                limit = 30
            )
            _uiState.update { st ->
                val nextId = if (keepCurrent && st.currentPuzzleId != null && batch.any { it.id == st.currentPuzzleId }) {
                    st.currentPuzzleId
                } else {
                    batch.firstOrNull()?.id
                }
                st.copy(queue = batch, currentPuzzleId = nextId, querying = false)
            }
        }
    }

    private fun appendMoreOffline(userRating: Int) {
        val theme = _uiState.value.selectedTheme
        if (theme == "daily") return
        val diff = _uiState.value.difficulty
        _uiState.update { it.copy(querying = true) }
        viewModelScope.launch {
            val extra = repository.loadOfflineBatch(
                userId = userId,
                themeKey = theme,
                userRating = userRating,
                difficulty = diff,
                limit = 30
            )
            _uiState.update { st ->
                val existingIds = st.queue.mapTo(HashSet()) { it.id }
                val fresh = extra.filter { it.id !in existingIds }
                st.copy(queue = st.queue + fresh, querying = false)
            }
        }
    }

    override fun onCleared() {
        repository.cancelActiveDownload()
        super.onCleared()
    }
}
