package com.example.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

enum class LichessDbPack(
    val id: String,
    val label: String,
    val targetCount: Int?, // null = complete official dump (~4.7M puzzles)
    val sizeHint: String,
    val description: String
) {
    STARTER(
        id = "starter",
        label = "10,000",
        targetCount = 10_000,
        sizeHint = "~2 MB",
        description = "Quick starter across all ratings and themes"
    ),
    STANDARD(
        id = "standard",
        label = "50,000",
        targetCount = 50_000,
        sizeHint = "~8 MB",
        description = "Balanced pack for everyday offline training"
    ),
    CLUB(
        id = "club",
        label = "250,000",
        targetCount = 250_000,
        sizeHint = "~35 MB",
        description = "Deep library including rare tactical motifs"
    ),
    FULL(
        id = "full",
        label = "Full DB",
        targetCount = null,
        sizeHint = "~310 MB",
        description = "Complete official Lichess database (~4.7M)"
    );

    companion object {
        fun fromId(id: String?): LichessDbPack? = entries.firstOrNull { it.id == id }
    }
}

data class DbDownloadProgress(
    val active: Boolean = false,
    val isImport: Boolean = false,
    val pack: LichessDbPack? = null,
    val rowsProcessed: Int = 0,
    val targetRows: Int? = null,
    val bytesRead: Long = 0L,
    val totalBytes: Long = -1L,
    val statusText: String = "",
    val errorMessage: String? = null
) {
    val fraction: Float?
        get() = when {
            targetRows != null && targetRows > 0 -> (rowsProcessed.toFloat() / targetRows).coerceIn(0f, 1f)
            totalBytes > 0L -> (bytesRead.toFloat() / totalBytes).coerceIn(0f, 1f)
            else -> null
        }
}

data class LocalDbMetadata(
    val sourceLabel: String = "Not downloaded",
    val packId: String? = null,
    val lastUpdatedMs: Long = 0L
)

data class PuzzleEntity(
    val id: String,
    val fen: String,
    val moves: String,
    val rating: Int,
    val popularity: Int,
    val plays: Int,
    val themes: String, // space-padded " mate mateIn2 " for exact LIKE '% tag %' matching
    val gameUrl: String,
    val openingTags: String,
    val bucket: Int // deterministic 0..99 hash bucket for fast random offline sampling
)

data class SolvedPuzzleEntity(
    val userId: String,
    val puzzleId: String,
    val solvedAtMs: Long = System.currentTimeMillis()
)

interface PuzzleDao {
    fun observeTotalCount(): Flow<Int>
    suspend fun getTotalCount(): Int
    suspend fun insertAll(puzzles: List<PuzzleEntity>)
    suspend fun findById(id: String): PuzzleEntity?
    suspend fun getAtOffset(offset: Int): PuzzleEntity?
    suspend fun queryUnsolvedMixInBucket(
        userId: String,
        bucket: Int,
        minRating: Int,
        maxRating: Int,
        limit: Int
    ): List<PuzzleEntity>

    suspend fun queryUnsolvedMixInRange(
        userId: String,
        minRating: Int,
        maxRating: Int,
        limit: Int,
        offset: Int
    ): List<PuzzleEntity>

    suspend fun queryAnyMixInRange(
        minRating: Int,
        maxRating: Int,
        limit: Int,
        offset: Int
    ): List<PuzzleEntity>

    suspend fun queryUnsolvedThemeInBucket(
        userId: String,
        bucket: Int,
        minRating: Int,
        maxRating: Int,
        themePattern: String,
        limit: Int
    ): List<PuzzleEntity>

    suspend fun queryUnsolvedThemeInRange(
        userId: String,
        minRating: Int,
        maxRating: Int,
        themePattern: String,
        limit: Int,
        offset: Int
    ): List<PuzzleEntity>

    suspend fun queryAnyTheme(
        themePattern: String,
        limit: Int,
        offset: Int
    ): List<PuzzleEntity>

    suspend fun clearAllPuzzles()
    suspend fun markSolved(entries: List<SolvedPuzzleEntity>)
    fun observeSolvedIds(userId: String): Flow<List<String>>
}

/**
 * High-throughput local SQLite database for the downloaded Lichess puzzle dump.
 * Uses compiled [android.database.sqlite.SQLiteStatement] batch inserts inside WAL transactions
 * so tens of thousands to millions of puzzles stream smoothly onto disk while remaining readable.
 */
class PuzzleDatabase private constructor(context: Context) {

    private val helper = Helper(context.applicationContext)
    private val daoImpl = SqlitePuzzleDao(helper)

    fun puzzleDao(): PuzzleDao = daoImpl

    fun vacuum() {
        helper.writableDatabase.execSQL("VACUUM")
    }

    private class Helper(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {
        override fun onConfigure(db: SQLiteDatabase) {
            super.onConfigure(db)
            db.enableWriteAheadLogging()
        }

        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS lichess_puzzles (
                    id TEXT NOT NULL PRIMARY KEY,
                    fen TEXT NOT NULL,
                    moves TEXT NOT NULL,
                    rating INTEGER NOT NULL,
                    popularity INTEGER NOT NULL,
                    plays INTEGER NOT NULL,
                    themes TEXT NOT NULL,
                    gameUrl TEXT NOT NULL,
                    openingTags TEXT NOT NULL,
                    bucket INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS idx_puzzles_bucket_rating ON lichess_puzzles(bucket, rating)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS idx_puzzles_rating ON lichess_puzzles(rating)"
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS solved_puzzles (
                    userId TEXT NOT NULL,
                    puzzleId TEXT NOT NULL,
                    solvedAtMs INTEGER NOT NULL,
                    PRIMARY KEY (userId, puzzleId)
                )
                """.trimIndent()
            )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            db.execSQL("DROP TABLE IF EXISTS lichess_puzzles")
            db.execSQL("DROP TABLE IF EXISTS solved_puzzles")
            onCreate(db)
        }
    }

    private class SqlitePuzzleDao(private val helper: Helper) : PuzzleDao {
        private val countFlow = MutableStateFlow(0)
        private val solvedVersion = MutableStateFlow(0L)
        @Volatile
        private var countLoaded = false

        private fun readCountSync(): Int {
            val db = helper.readableDatabase
            db.rawQuery("SELECT COUNT(*) FROM lichess_puzzles", null).use { c ->
                return if (c.moveToFirst()) c.getInt(0) else 0
            }
        }

        private fun readSolvedSync(userId: String): List<String> {
            val db = helper.readableDatabase
            val out = mutableListOf<String>()
            db.rawQuery(
                "SELECT puzzleId FROM solved_puzzles WHERE userId = ?",
                arrayOf(userId)
            ).use { c ->
                while (c.moveToNext()) out.add(c.getString(0))
            }
            return out
        }

        private fun refreshCountSync() {
            countLoaded = true
            countFlow.value = readCountSync()
        }

        override fun observeTotalCount(): Flow<Int> = flow {
            if (!countLoaded) {
                val initial = withContext(Dispatchers.IO) { readCountSync() }
                countLoaded = true
                countFlow.value = initial
            }
            emitAll(countFlow.asStateFlow())
        }

        override suspend fun getTotalCount(): Int = withContext(Dispatchers.IO) {
            val n = readCountSync()
            countLoaded = true
            countFlow.value = n
            n
        }

        override suspend fun insertAll(puzzles: List<PuzzleEntity>) = withContext(Dispatchers.IO) {
            if (puzzles.isEmpty()) return@withContext
            val db = helper.writableDatabase
            val stmt = db.compileStatement(
                """
                INSERT OR IGNORE INTO lichess_puzzles
                (id, fen, moves, rating, popularity, plays, themes, gameUrl, openingTags, bucket)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent()
            )
            db.beginTransactionNonExclusive()
            try {
                for (p in puzzles) {
                    stmt.clearBindings()
                    stmt.bindString(1, p.id)
                    stmt.bindString(2, p.fen)
                    stmt.bindString(3, p.moves)
                    stmt.bindLong(4, p.rating.toLong())
                    stmt.bindLong(5, p.popularity.toLong())
                    stmt.bindLong(6, p.plays.toLong())
                    stmt.bindString(7, p.themes)
                    stmt.bindString(8, p.gameUrl)
                    stmt.bindString(9, p.openingTags)
                    stmt.bindLong(10, p.bucket.toLong())
                    stmt.executeInsert()
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
                stmt.close()
            }
            refreshCountSync()
        }

        override suspend fun findById(id: String): PuzzleEntity? = withContext(Dispatchers.IO) {
            helper.readableDatabase.rawQuery(
                "SELECT id, fen, moves, rating, popularity, plays, themes, gameUrl, openingTags, bucket FROM lichess_puzzles WHERE id = ? LIMIT 1",
                arrayOf(id)
            ).use { c -> if (c.moveToFirst()) c.toEntity() else null }
        }

        override suspend fun getAtOffset(offset: Int): PuzzleEntity? = withContext(Dispatchers.IO) {
            helper.readableDatabase.rawQuery(
                "SELECT id, fen, moves, rating, popularity, plays, themes, gameUrl, openingTags, bucket FROM lichess_puzzles LIMIT 1 OFFSET ?",
                arrayOf(offset.coerceAtLeast(0).toString())
            ).use { c -> if (c.moveToFirst()) c.toEntity() else null }
        }

        override suspend fun queryUnsolvedMixInBucket(
            userId: String,
            bucket: Int,
            minRating: Int,
            maxRating: Int,
            limit: Int
        ): List<PuzzleEntity> = queryList(
            """
            SELECT p.id, p.fen, p.moves, p.rating, p.popularity, p.plays, p.themes, p.gameUrl, p.openingTags, p.bucket
            FROM lichess_puzzles p
            WHERE p.bucket = ?
              AND p.rating BETWEEN ? AND ?
              AND NOT EXISTS (
                  SELECT 1 FROM solved_puzzles s
                  WHERE s.userId = ? AND s.puzzleId = p.id
              )
            LIMIT ?
            """.trimIndent(),
            arrayOf(bucket.toString(), minRating.toString(), maxRating.toString(), userId, limit.toString())
        )

        override suspend fun queryUnsolvedMixInRange(
            userId: String,
            minRating: Int,
            maxRating: Int,
            limit: Int,
            offset: Int
        ): List<PuzzleEntity> = queryList(
            """
            SELECT p.id, p.fen, p.moves, p.rating, p.popularity, p.plays, p.themes, p.gameUrl, p.openingTags, p.bucket
            FROM lichess_puzzles p
            WHERE p.rating BETWEEN ? AND ?
              AND NOT EXISTS (
                  SELECT 1 FROM solved_puzzles s
                  WHERE s.userId = ? AND s.puzzleId = p.id
              )
            LIMIT ? OFFSET ?
            """.trimIndent(),
            arrayOf(minRating.toString(), maxRating.toString(), userId, limit.toString(), offset.coerceAtLeast(0).toString())
        )

        override suspend fun queryAnyMixInRange(
            minRating: Int,
            maxRating: Int,
            limit: Int,
            offset: Int
        ): List<PuzzleEntity> = queryList(
            """
            SELECT id, fen, moves, rating, popularity, plays, themes, gameUrl, openingTags, bucket
            FROM lichess_puzzles
            WHERE rating BETWEEN ? AND ?
            LIMIT ? OFFSET ?
            """.trimIndent(),
            arrayOf(minRating.toString(), maxRating.toString(), limit.toString(), offset.coerceAtLeast(0).toString())
        )

        override suspend fun queryUnsolvedThemeInBucket(
            userId: String,
            bucket: Int,
            minRating: Int,
            maxRating: Int,
            themePattern: String,
            limit: Int
        ): List<PuzzleEntity> = queryList(
            """
            SELECT p.id, p.fen, p.moves, p.rating, p.popularity, p.plays, p.themes, p.gameUrl, p.openingTags, p.bucket
            FROM lichess_puzzles p
            WHERE p.bucket = ?
              AND p.rating BETWEEN ? AND ?
              AND p.themes LIKE ?
              AND NOT EXISTS (
                  SELECT 1 FROM solved_puzzles s
                  WHERE s.userId = ? AND s.puzzleId = p.id
              )
            LIMIT ?
            """.trimIndent(),
            arrayOf(bucket.toString(), minRating.toString(), maxRating.toString(), themePattern, userId, limit.toString())
        )

        override suspend fun queryUnsolvedThemeInRange(
            userId: String,
            minRating: Int,
            maxRating: Int,
            themePattern: String,
            limit: Int,
            offset: Int
        ): List<PuzzleEntity> = queryList(
            """
            SELECT p.id, p.fen, p.moves, p.rating, p.popularity, p.plays, p.themes, p.gameUrl, p.openingTags, p.bucket
            FROM lichess_puzzles p
            WHERE p.rating BETWEEN ? AND ?
              AND p.themes LIKE ?
              AND NOT EXISTS (
                  SELECT 1 FROM solved_puzzles s
                  WHERE s.userId = ? AND s.puzzleId = p.id
              )
            LIMIT ? OFFSET ?
            """.trimIndent(),
            arrayOf(minRating.toString(), maxRating.toString(), themePattern, userId, limit.toString(), offset.coerceAtLeast(0).toString())
        )

        override suspend fun queryAnyTheme(
            themePattern: String,
            limit: Int,
            offset: Int
        ): List<PuzzleEntity> = queryList(
            """
            SELECT id, fen, moves, rating, popularity, plays, themes, gameUrl, openingTags, bucket
            FROM lichess_puzzles
            WHERE themes LIKE ?
            LIMIT ? OFFSET ?
            """.trimIndent(),
            arrayOf(themePattern, limit.toString(), offset.coerceAtLeast(0).toString())
        )

        override suspend fun clearAllPuzzles() = withContext(Dispatchers.IO) {
            helper.writableDatabase.execSQL("DELETE FROM lichess_puzzles")
            countLoaded = true
            countFlow.value = 0
        }

        override suspend fun markSolved(entries: List<SolvedPuzzleEntity>) = withContext(Dispatchers.IO) {
            if (entries.isEmpty()) return@withContext
            val db = helper.writableDatabase
            val stmt = db.compileStatement(
                "INSERT OR IGNORE INTO solved_puzzles (userId, puzzleId, solvedAtMs) VALUES (?, ?, ?)"
            )
            db.beginTransactionNonExclusive()
            try {
                for (e in entries) {
                    stmt.clearBindings()
                    stmt.bindString(1, e.userId)
                    stmt.bindString(2, e.puzzleId)
                    stmt.bindLong(3, e.solvedAtMs)
                    stmt.executeInsert()
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
                stmt.close()
            }
            solvedVersion.value += 1L
        }

        override fun observeSolvedIds(userId: String): Flow<List<String>> =
            solvedVersion.map { withContext(Dispatchers.IO) { readSolvedSync(userId) } }

        private suspend fun queryList(sql: String, args: Array<String>): List<PuzzleEntity> =
            withContext(Dispatchers.IO) {
                val out = mutableListOf<PuzzleEntity>()
                helper.readableDatabase.rawQuery(sql, args).use { c ->
                    while (c.moveToNext()) out.add(c.toEntity())
                }
                out
            }

        private fun Cursor.toEntity(): PuzzleEntity = PuzzleEntity(
            id = getString(0),
            fen = getString(1),
            moves = getString(2),
            rating = getInt(3),
            popularity = getInt(4),
            plays = getInt(5),
            themes = getString(6),
            gameUrl = getString(7),
            openingTags = getString(8),
            bucket = getInt(9)
        )
    }

    companion object {
        const val DB_NAME = "staunton_puzzles.db"
        private const val DB_VERSION = 1

        @Volatile
        private var instance: PuzzleDatabase? = null

        fun getInstance(context: Context): PuzzleDatabase {
            return instance ?: synchronized(this) {
                instance ?: PuzzleDatabase(context.applicationContext).also { instance = it }
            }
        }
    }
}
