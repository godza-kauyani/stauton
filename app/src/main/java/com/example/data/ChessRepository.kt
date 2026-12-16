package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ChessRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing cloud sync.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun gamesCol(uid: String) = userDoc(uid).collection("games")

    fun observeUserProfile(userId: String): Flow<UserProfile?> {
        val path = "users/$userId"
        return userDoc(userId)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val root = unwrapFirestoreFlowError(error)
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(root, OperationType.GET, path)
                }
                throw root
            }
    }

    suspend fun ensureUserProfile(displayName: String): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val docRef = userDoc(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val initial = UserProfile(
                    userId = uid,
                    displayName = displayName.ifBlank { "Player" }.take(100)
                )
                docRef.set(initial.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePreferences(profile: UserProfile): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val docRef = userDoc(uid)
            val updates = mutableMapOf<String, Any?>(
                "displayName" to profile.displayName.take(100),
                "boardThemeId" to profile.boardThemeId.take(40),
                "pieceSetId" to profile.pieceSetId.take(40),
                "customLightHex" to profile.customLightHex?.coerceIn(0L, 4294967295L),
                "customDarkHex" to profile.customDarkHex?.coerceIn(0L, 4294967295L),
                "customHighlightHex" to profile.customHighlightHex?.coerceIn(0L, 4294967295L),
                "appAppearance" to profile.appearanceEnum().name,
                "figurineNotation" to profile.figurineNotation,
                "showCoordinates" to profile.showCoordinates,
                "showLegalMoves" to profile.showLegalMoves,
                "showEvalBar" to profile.showEvalBar,
                "showBestMoveArrow" to profile.showBestMoveArrow,
                "soundEnabled" to profile.soundEnabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            @Suppress("UNCHECKED_CAST")
            val filtered = updates.filterValues { it != null } as Map<String, Any>
            docRef.update(filtered).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePuzzleStats(
        rating: Long,
        streak: Long,
        bestStreak: Long,
        solved: Long,
        attempted: Long,
        solvedIds: List<String>
    ): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val updates = mapOf<String, Any>(
                "puzzleRating" to rating.coerceIn(0L, 4000L),
                "puzzleStreak" to streak.coerceIn(0L, 100000L),
                "bestPuzzleStreak" to bestStreak.coerceIn(0L, 100000L),
                "puzzlesSolved" to solved.coerceIn(0L, 1000000L),
                "puzzlesAttempted" to attempted.coerceIn(0L, 1000000L),
                "solvedPuzzleIds" to solvedIds.distinct().take(500),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            userDoc(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMasteredOpenings(masteredIds: List<String>): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            userDoc(uid).update(
                mapOf(
                    "masteredOpeningIds" to masteredIds.distinct().take(200),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeGames(userId: String): Flow<List<SavedGame>> {
        val path = "users/$userId/games"
        return gamesCol(userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(SavedGame::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val root = unwrapFirestoreFlowError(error)
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(root, OperationType.LIST, path)
                }
                throw root
            }
    }

    suspend fun saveGame(game: SavedGame): Result<String> {
        var path = "users/unknown/games"
        return try {
            val uid = requireUserId()
            require(game.pgn.isNotBlank()) { "Game PGN cannot be empty" }
            require(game.finalFen.length >= 10) { "Final FEN is invalid" }
            val docRef = gamesCol(uid).document()
            path = docRef.path
            docRef.set(game.toCreateMap(uid)).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateGameAnalysis(
        gameId: String,
        whiteAccuracy: Double,
        blackAccuracy: Double,
        evalsCp: List<Long>,
        annotatedPgn: String
    ): Result<Unit> {
        var path = "users/unknown/games/$gameId"
        return try {
            val uid = requireUserId()
            require(gameId.isNotBlank()) { "Game ID must not be blank" }
            val docRef = gamesCol(uid).document(gameId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "analyzed" to true,
                    "whiteAccuracy" to whiteAccuracy.coerceIn(0.0, 100.0),
                    "blackAccuracy" to blackAccuracy.coerceIn(0.0, 100.0),
                    "evalsCp" to evalsCp.take(600),
                    "pgn" to annotatedPgn.take(50000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateGameNotes(gameId: String, notes: String): Result<Unit> {
        var path = "users/unknown/games/$gameId"
        return try {
            val uid = requireUserId()
            require(gameId.isNotBlank()) { "Game ID must not be blank" }
            val docRef = gamesCol(uid).document(gameId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "notes" to notes.take(2000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteGame(gameId: String): Result<Unit> {
        var path = "users/unknown/games/$gameId"
        return try {
            val uid = requireUserId()
            require(gameId.isNotBlank()) { "Game ID must not be blank" }
            val docRef = gamesCol(uid).document(gameId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
