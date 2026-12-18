package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.chess.ChessPuzzle
import com.example.chess.LichessPuzzleParser
import com.example.chess.PuzzleDifficulty
import com.example.chess.RawPuzzleRow
import com.github.luben.zstd.ZstdInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.PushbackInputStream
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import kotlin.random.Random

private val Context.lichessDbPrefs by preferencesDataStore(name = "lichess_puzzle_prefs")

/**
 * Offline-first repository for the official CC0 Lichess puzzle database.
 * Streams `https://database.lichess.org/lichess_db_puzzle.csv.zst` (or user-selected
 * `.csv`, `.csv.zst`, `.csv.gz` files) directly into a local Room SQLite database.
 * Once stored on device, all puzzle queries, theme/difficulty filtering, daily puzzles,
 * ID lookups, and solved tracking run 100% offline with zero network calls.
 */
class LichessPuzzleRepository(private val appContext: Context) {

    private val database: PuzzleDatabase = PuzzleDatabase.getInstance(appContext)
    private val dao: PuzzleDao = database.puzzleDao()

    private val downloadClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val _downloadProgress = MutableStateFlow(DbDownloadProgress())
    val downloadProgress: StateFlow<DbDownloadProgress> = _downloadProgress.asStateFlow()

    @Volatile
    private var activeCall: Call? = null

    private val keySourceLabel = stringPreferencesKey("db_source_label")
    private val keyPackId = stringPreferencesKey("db_pack_id")
    private val keyLastUpdatedMs = longPreferencesKey("db_last_updated_ms")

    val totalCount: Flow<Int> = dao.observeTotalCount()

    val metadata: Flow<LocalDbMetadata> = appContext.lichessDbPrefs.data.map { prefs ->
        LocalDbMetadata(
            sourceLabel = prefs[keySourceLabel] ?: "Not downloaded",
            packId = prefs[keyPackId],
            lastUpdatedMs = prefs[keyLastUpdatedMs] ?: 0L
        )
    }

    fun observeSolvedIds(userId: String): Flow<List<String>> = dao.observeSolvedIds(userId)

    suspend fun getTotalCountOnce(): Int = withContext(Dispatchers.IO) { dao.getTotalCount() }

    suspend fun getDatabaseSizeBytes(): Long = withContext(Dispatchers.IO) {
        val base = appContext.getDatabasePath(PuzzleDatabase.DB_NAME)
        val files = listOf(base, File("${base.path}-wal"), File("${base.path}-shm"))
        files.sumOf { if (it.exists()) it.length() else 0L }
    }

    suspend fun markSolvedLocally(userId: String, puzzleId: String) = withContext(Dispatchers.IO) {
        dao.markSolved(listOf(SolvedPuzzleEntity(userId = userId, puzzleId = puzzleId)))
    }

    suspend fun seedSolvedIds(userId: String, ids: List<String>) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        val entities = ids.distinct().map { SolvedPuzzleEntity(userId = userId, puzzleId = it) }
        dao.markSolved(entities)
    }

    /**
     * One-time migration for any puzzles previously saved in the flat CSV cache file.
     */
    suspend fun migrateLegacyCsvCacheIfNeeded(): Int = withContext(Dispatchers.IO) {
        val legacy = File(appContext.filesDir, LEGACY_CACHE_FILENAME)
        if (!legacy.exists()) return@withContext 0
        if (dao.getTotalCount() > 0) {
            legacy.delete()
            return@withContext 0
        }
        var imported = 0
        try {
            val batch = ArrayList<PuzzleEntity>(BATCH_SIZE)
            legacy.bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (line in lines) {
                    val raw = LichessPuzzleParser.parseCsvLineFast(line) ?: continue
                    batch.add(raw.toEntity())
                    imported++
                    if (batch.size >= BATCH_SIZE) {
                        dao.insertAll(batch)
                        batch.clear()
                    }
                }
            }
            if (batch.isNotEmpty()) dao.insertAll(batch)
            if (imported > 0) {
                saveMetadata("Migrated local cache", null)
            }
            legacy.delete()
        } catch (e: Exception) {
            Log.w(TAG, "Legacy puzzle cache migration skipped: ${e.message}")
        }
        imported
    }

    /**
     * Queries a batch of strictly validated puzzles entirely from the local SQLite database.
     * Performs zero network calls.
     */
    suspend fun loadOfflineBatch(
        userId: String,
        themeKey: String,
        userRating: Int,
        difficulty: PuzzleDifficulty,
        limit: Int = 30
    ): List<ChessPuzzle> = withContext(Dispatchers.IO) {
        val total = dao.getTotalCount()
        if (total == 0) return@withContext emptyList()

        if (themeKey == "daily") {
            return@withContext listOfNotNull(getOfflineDailyPuzzle(total))
        }

        val minR = (userRating + difficulty.minDelta).coerceIn(400, 3100)
        val maxR = (userRating + difficulty.maxDelta).coerceIn(minR + 150, 3500)
        val targetRating = (userRating + (difficulty.minDelta + difficulty.maxDelta) / 2).coerceIn(400, 3200)
        val fetchLimit = (limit * 2).coerceAtLeast(40)
        val picked = linkedMapOf<String, PuzzleEntity>()

        if (themeKey == "mix") {
            // Fast O(log N) bucketed sampling across up to 6 random buckets
            val triedBuckets = HashSet<Int>()
            for (attempt in 0 until 6) {
                val bucket = Random.nextInt(NUM_BUCKETS)
                if (!triedBuckets.add(bucket)) continue
                val rows = dao.queryUnsolvedMixInBucket(userId, bucket, minR, maxR, fetchLimit)
                for (r in rows) picked[r.id] = r
                if (picked.size >= fetchLimit) break
            }
            if (picked.size < limit) {
                val offset = Random.nextInt(0, (total / 20).coerceIn(1, 2000))
                dao.queryUnsolvedMixInRange(userId, minR, maxR, fetchLimit, offset)
                    .forEach { picked[it.id] = it }
            }
            if (picked.size < limit) {
                dao.queryUnsolvedMixInRange(userId, minR, maxR, fetchLimit, 0)
                    .forEach { picked[it.id] = it }
            }
            if (picked.size < limit) {
                // Widen rating band if user has exhausted nearby puzzles
                val wideMin = (minR - 500).coerceAtLeast(400)
                val wideMax = (maxR + 500).coerceAtMost(3500)
                dao.queryUnsolvedMixInRange(userId, wideMin, wideMax, fetchLimit, 0)
                    .forEach { picked[it.id] = it }
            }
            if (picked.size < limit) {
                // Final fallback: any puzzle in database (including already solved)
                val offset = Random.nextInt(0, total.coerceAtMost(2000))
                dao.queryAnyMixInRange(400, 3500, fetchLimit, offset)
                    .forEach { picked[it.id] = it }
            }
        } else {
            val pattern = "% $themeKey %"
            val triedBuckets = HashSet<Int>()
            for (attempt in 0 until 5) {
                val bucket = Random.nextInt(NUM_BUCKETS)
                if (!triedBuckets.add(bucket)) continue
                val rows = dao.queryUnsolvedThemeInBucket(userId, bucket, minR, maxR, pattern, fetchLimit)
                for (r in rows) picked[r.id] = r
                if (picked.size >= fetchLimit) break
            }
            if (picked.size < limit) {
                dao.queryUnsolvedThemeInRange(userId, minR, maxR, pattern, fetchLimit, 0)
                    .forEach { picked[it.id] = it }
            }
            if (picked.size < limit) {
                // Widen to all ratings for rarer themes in smaller offline packs
                dao.queryUnsolvedThemeInRange(userId, 400, 3500, pattern, fetchLimit, 0)
                    .forEach { picked[it.id] = it }
            }
            if (picked.size < limit) {
                dao.queryAnyTheme(pattern, fetchLimit, 0)
                    .forEach { picked[it.id] = it }
            }
        }

        val validated = picked.values
            .shuffled()
            .sortedBy { kotlin.math.abs(it.rating - targetRating) / 180 }
            .mapNotNull { it.toChessPuzzle(isDaily = false) }
            .take(limit)

        validated
    }

    /**
     * Picks a consistent deterministic "Puzzle of the Day" purely from the local database.
     */
    suspend fun getOfflineDailyPuzzle(knownTotal: Int? = null): ChessPuzzle? = withContext(Dispatchers.IO) {
        val total = knownTotal ?: dao.getTotalCount()
        if (total <= 0) return@withContext null
        val epochDay = System.currentTimeMillis() / 86_400_000L
        val span = total.coerceAtMost(100_000).toLong()
        val startOffset = (((epochDay * 2_654_435_761L) and 0x7fff_ffffL) % span).toInt()
        for (delta in 0 until 8) {
            val offset = (startOffset + delta) % span.toInt()
            val entity = dao.getAtOffset(offset) ?: continue
            val puzzle = entity.toChessPuzzle(isDaily = true)
            if (puzzle != null) return@withContext puzzle
        }
        null
    }

    /**
     * Looks up a puzzle by Lichess ID or training URL strictly inside the local database.
     */
    suspend fun findOfflineById(rawInput: String): Result<ChessPuzzle> = withContext(Dispatchers.IO) {
        val cleaned = LichessPuzzleParser.extractPuzzleId(rawInput)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Enter a valid Lichess puzzle ID (e.g. 00sHx).")
            )
        val entity = dao.findById(cleaned)
            ?: return@withContext Result.failure(
                Exception("Puzzle #$cleaned is not in your downloaded database.")
            )
        val puzzle = entity.toChessPuzzle(isDaily = false)
            ?: return@withContext Result.failure(Exception("Stored puzzle #$cleaned could not be parsed."))
        Result.success(puzzle)
    }

    fun cancelActiveDownload() {
        activeCall?.cancel()
        activeCall = null
    }

    /**
     * Streams the official Lichess puzzle database (`lichess_db_puzzle.csv.zst`) directly
     * into the local Room database without keeping the full archive on disk or in RAM.
     * Any rows committed before cancellation remain stored and immediately playable offline.
     */
    suspend fun downloadOfficialDatabase(pack: LichessDbPack): Result<Int> = withContext(Dispatchers.IO) {
        _downloadProgress.value = DbDownloadProgress(
            active = true,
            isImport = false,
            pack = pack,
            targetRows = pack.targetCount,
            statusText = "Connecting to database.lichess.org…"
        )
        var processed = 0
        var lastUiUpdateMs = 0L
        var reachedTarget = false
        try {
            val request = Request.Builder()
                .url(OFFICIAL_LICHESS_DB_URL)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            val call = downloadClient.newCall(request)
            activeCall = call

            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw Exception("Server returned HTTP ${resp.code}.")
                }
                val body = resp.body ?: throw Exception("Empty response from Lichess.")
                val totalBytes = body.contentLength()
                val counter = CountingInputStream(body.byteStream())

                BufferedInputStream(counter, STREAM_BUFFER_BYTES).use { buffered ->
                    ZstdInputStream(buffered).use { zstd ->
                        BufferedReader(InputStreamReader(zstd, Charsets.UTF_8), STREAM_BUFFER_BYTES).use { reader ->
                            val batch = ArrayList<PuzzleEntity>(BATCH_SIZE)
                            var line = reader.readLine()
                            while (line != null) {
                                currentCoroutineContext().ensureActive()
                                val raw = LichessPuzzleParser.parseCsvLineFast(line)
                                if (raw != null) {
                                    batch.add(raw.toEntity())
                                    processed++
                                    if (batch.size >= BATCH_SIZE) {
                                        dao.insertAll(batch)
                                        batch.clear()
                                    }
                                    val target = pack.targetCount
                                    val now = System.currentTimeMillis()
                                    if (now - lastUiUpdateMs >= 160L || (target != null && processed >= target)) {
                                        lastUiUpdateMs = now
                                        val downloadedStr = LichessPuzzleParser.formatBytes(counter.bytesRead)
                                        val label = if (target != null) {
                                            "${LichessPuzzleParser.formatCount(processed)} / ${LichessPuzzleParser.formatCount(target)} · $downloadedStr"
                                        } else if (totalBytes > 0L) {
                                            "${LichessPuzzleParser.formatCount(processed)} puzzles · $downloadedStr / ${LichessPuzzleParser.formatBytes(totalBytes)}"
                                        } else {
                                            "${LichessPuzzleParser.formatCount(processed)} puzzles · $downloadedStr"
                                        }
                                        _downloadProgress.value = DbDownloadProgress(
                                            active = true,
                                            isImport = false,
                                            pack = pack,
                                            rowsProcessed = processed,
                                            targetRows = target,
                                            bytesRead = counter.bytesRead,
                                            totalBytes = totalBytes,
                                            statusText = label
                                        )
                                    }
                                    if (target != null && processed >= target) {
                                        if (batch.isNotEmpty()) {
                                            dao.insertAll(batch)
                                            batch.clear()
                                        }
                                        reachedTarget = true
                                        call.cancel()
                                        break
                                    }
                                }
                                line = reader.readLine()
                            }
                            if (batch.isNotEmpty()) {
                                dao.insertAll(batch)
                                batch.clear()
                            }
                        }
                    }
                }
            }

            if (processed == 0) {
                val msg = "No puzzles were read from the Lichess archive."
                _downloadProgress.value = DbDownloadProgress(errorMessage = msg)
                return@withContext Result.failure(Exception(msg))
            }

            val totalStored = dao.getTotalCount()
            saveMetadata("database.lichess.org", pack.id)
            _downloadProgress.value = DbDownloadProgress()
            Result.success(totalStored)
        } catch (e: CancellationException) {
            if (processed > 0) {
                saveMetadata("database.lichess.org (partial)", null)
            }
            _downloadProgress.value = DbDownloadProgress()
            throw e
        } catch (e: Exception) {
            // Closing the socket early after hitting the target count (or user cancel) is expected
            if ((reachedTarget || activeCall == null) && processed > 0) {
                saveMetadata(
                    if (reachedTarget) "database.lichess.org" else "database.lichess.org (partial)",
                    if (reachedTarget) pack.id else null
                )
                _downloadProgress.value = DbDownloadProgress()
                return@withContext Result.success(dao.getTotalCount())
            }
            if (processed > 0) {
                saveMetadata("database.lichess.org (partial)", null)
            }
            val friendly = when {
                e.message?.contains("Unable to resolve host", ignoreCase = true) == true ->
                    "You appear to be offline. Connect once to download, or import a Lichess CSV / .zst file."
                e.message?.contains("Canceled", ignoreCase = true) == true ->
                    "Download cancelled. ${LichessPuzzleParser.formatCount(processed)} puzzles kept offline."
                else -> e.message ?: "Download failed. Check your connection and retry."
            }
            Log.w(TAG, "Lichess DB download failed after $processed rows: ${e.message}")
            _downloadProgress.value = DbDownloadProgress(errorMessage = friendly)
            Result.failure(Exception(friendly))
        } finally {
            activeCall = null
        }
    }

    /**
     * Imports a user-selected local Lichess database file (`.csv`, `.csv.zst`, or `.csv.gz`)
     * directly into Room SQLite using magic-byte auto-detection.
     */
    suspend fun importFromFileUri(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        _downloadProgress.value = DbDownloadProgress(
            active = true,
            isImport = true,
            statusText = "Opening file…"
        )
        var processed = 0
        var lastUiUpdateMs = 0L
        try {
            val rawStream = appContext.contentResolver.openInputStream(uri)
                ?: throw Exception("Unable to open the selected file.")
            val beforeCount = dao.getTotalCount()

            rawStream.use { input ->
                openDecompressedStream(input).use { decoded ->
                    BufferedReader(InputStreamReader(decoded, Charsets.UTF_8), STREAM_BUFFER_BYTES).use { reader ->
                        val batch = ArrayList<PuzzleEntity>(BATCH_SIZE)
                        var line = reader.readLine()
                        while (line != null) {
                            currentCoroutineContext().ensureActive()
                            val raw = LichessPuzzleParser.parseCsvLineFast(line)
                            if (raw != null) {
                                batch.add(raw.toEntity())
                                processed++
                                if (batch.size >= BATCH_SIZE) {
                                    dao.insertAll(batch)
                                    batch.clear()
                                }
                                val now = System.currentTimeMillis()
                                if (now - lastUiUpdateMs >= 160L) {
                                    lastUiUpdateMs = now
                                    _downloadProgress.value = DbDownloadProgress(
                                        active = true,
                                        isImport = true,
                                        rowsProcessed = processed,
                                        statusText = "Imported ${LichessPuzzleParser.formatCount(processed)} puzzles…"
                                    )
                                }
                            }
                            line = reader.readLine()
                        }
                        if (batch.isNotEmpty()) {
                            dao.insertAll(batch)
                            batch.clear()
                        }
                    }
                }
            }

            if (processed == 0) {
                val msg = "No valid Lichess puzzle rows found in that file."
                _downloadProgress.value = DbDownloadProgress(errorMessage = msg)
                return@withContext Result.failure(Exception(msg))
            }

            val afterCount = dao.getTotalCount()
            val added = (afterCount - beforeCount).coerceAtLeast(0)
            saveMetadata("Imported Lichess file", null)
            _downloadProgress.value = DbDownloadProgress()
            Result.success(added)
        } catch (e: CancellationException) {
            if (processed > 0) saveMetadata("Imported file (partial)", null)
            _downloadProgress.value = DbDownloadProgress()
            throw e
        } catch (e: Exception) {
            val msg = "Import failed: ${e.message ?: "unsupported file format"}"
            Log.w(TAG, msg)
            _downloadProgress.value = DbDownloadProgress(errorMessage = msg)
            Result.failure(Exception(msg))
        }
    }

    fun clearDownloadError() {
        val cur = _downloadProgress.value
        if (!cur.active && cur.errorMessage != null) {
            _downloadProgress.value = DbDownloadProgress()
        }
    }

    suspend fun clearLocalDatabase() = withContext(Dispatchers.IO) {
        cancelActiveDownload()
        dao.clearAllPuzzles()
        try {
            database.vacuum()
        } catch (e: Exception) {
            Log.w(TAG, "VACUUM skipped: ${e.message}")
        }
        appContext.lichessDbPrefs.edit { prefs ->
            prefs.remove(keySourceLabel)
            prefs.remove(keyPackId)
            prefs.remove(keyLastUpdatedMs)
        }
    }

    private suspend fun saveMetadata(sourceLabel: String, packId: String?) {
        appContext.lichessDbPrefs.edit { prefs ->
            prefs[keySourceLabel] = sourceLabel
            if (packId != null) prefs[keyPackId] = packId else prefs.remove(keyPackId)
            prefs[keyLastUpdatedMs] = System.currentTimeMillis()
        }
    }

    private fun openDecompressedStream(raw: InputStream): InputStream {
        val pb = PushbackInputStream(BufferedInputStream(raw, STREAM_BUFFER_BYTES), 4)
        val header = ByteArray(4)
        val read = pb.read(header, 0, 4)
        if (read > 0) pb.unread(header, 0, read)
        return when {
            read >= 4 &&
                header[0] == 0x28.toByte() &&
                header[1] == 0xB5.toByte() &&
                header[2] == 0x2F.toByte() &&
                header[3] == 0xFD.toByte() -> ZstdInputStream(pb)
            read >= 2 &&
                header[0] == 0x1F.toByte() &&
                header[1] == 0x8B.toByte() -> GZIPInputStream(pb, STREAM_BUFFER_BYTES)
            else -> pb
        }
    }

    private fun RawPuzzleRow.toEntity(): PuzzleEntity = PuzzleEntity(
        id = id,
        fen = fen,
        moves = moves,
        rating = rating,
        popularity = popularity,
        plays = plays,
        themes = themesPadded,
        gameUrl = gameUrl,
        openingTags = openingTags,
        bucket = bucket
    )

    private fun PuzzleEntity.toChessPuzzle(isDaily: Boolean): ChessPuzzle? =
        LichessPuzzleParser.fromDatabaseRow(
            id = id,
            preSetupFen = fen,
            allMovesUci = moves.split(' ').filter { it.isNotBlank() },
            rating = rating,
            popularity = popularity,
            plays = plays,
            themes = themes.trim().split(' ').filter { it.isNotBlank() },
            gameUrl = gameUrl.takeIf { it.isNotBlank() },
            openingTags = openingTags.split(' ').filter { it.isNotBlank() },
            isDaily = isDaily
        )

    private class CountingInputStream(input: InputStream) : FilterInputStream(input) {
        @Volatile
        var bytesRead: Long = 0L
            private set

        override fun read(): Int {
            val b = super.read()
            if (b != -1) bytesRead++
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) bytesRead += n
            return n
        }
    }

    companion object {
        private const val TAG = "LichessPuzzleRepo"
        const val OFFICIAL_LICHESS_DB_URL = "https://database.lichess.org/lichess_db_puzzle.csv.zst"
        private const val USER_AGENT = "StauntonChessAndroid/1.0"
        private const val LEGACY_CACHE_FILENAME = "lichess_puzzles_cache.csv"
        private const val BATCH_SIZE = 2000
        private const val STREAM_BUFFER_BYTES = 65_536
        private const val NUM_BUCKETS = 100
    }
}
