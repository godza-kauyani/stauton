package com.example.data

import androidx.annotation.Keep
import com.example.ui.theme.AppAppearance
import com.example.ui.theme.BoardThemes
import com.example.ui.theme.PieceSetStyle
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Player",
    val puzzleRating: Long = 1200L,
    val puzzleStreak: Long = 0L,
    val bestPuzzleStreak: Long = 0L,
    val puzzlesSolved: Long = 0L,
    val puzzlesAttempted: Long = 0L,
    val solvedPuzzleIds: List<String> = emptyList(),
    val masteredOpeningIds: List<String> = emptyList(),
    val boardThemeId: String = BoardThemes.Tournament.id,
    val pieceSetId: String = PieceSetStyle.NEO.id,
    val customLightHex: Long? = null,
    val customDarkHex: Long? = null,
    val customHighlightHex: Long? = null,
    val appAppearance: String = AppAppearance.DARK.name,
    val figurineNotation: Boolean = false,
    val showCoordinates: Boolean = true,
    val showLegalMoves: Boolean = true,
    val showEvalBar: Boolean = true,
    val showBestMoveArrow: Boolean = true,
    val soundEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun appearanceEnum(): AppAppearance = AppAppearance.fromName(appAppearance)
    fun pieceSetEnum(): PieceSetStyle = PieceSetStyle.fromId(pieceSetId)

    fun toCreateMap(uid: String): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "userId" to uid,
            "displayName" to displayName.take(100),
            "puzzleRating" to puzzleRating.coerceIn(0L, 4000L),
            "puzzleStreak" to puzzleStreak.coerceIn(0L, 100000L),
            "bestPuzzleStreak" to bestPuzzleStreak.coerceIn(0L, 100000L),
            "puzzlesSolved" to puzzlesSolved.coerceIn(0L, 1000000L),
            "puzzlesAttempted" to puzzlesAttempted.coerceIn(0L, 1000000L),
            "solvedPuzzleIds" to solvedPuzzleIds.take(500),
            "masteredOpeningIds" to masteredOpeningIds.take(200),
            "boardThemeId" to boardThemeId.ifBlank { BoardThemes.Tournament.id }.take(40),
            "pieceSetId" to pieceSetId.ifBlank { PieceSetStyle.NEO.id }.take(40),
            "customLightHex" to customLightHex?.coerceIn(0L, 4294967295L),
            "customDarkHex" to customDarkHex?.coerceIn(0L, 4294967295L),
            "customHighlightHex" to customHighlightHex?.coerceIn(0L, 4294967295L),
            "appAppearance" to appearanceEnum().name,
            "figurineNotation" to figurineNotation,
            "showCoordinates" to showCoordinates,
            "showLegalMoves" to showLegalMoves,
            "showEvalBar" to showEvalBar,
            "showBestMoveArrow" to showBestMoveArrow,
            "soundEnabled" to soundEnabled,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class SavedGame(
    @DocumentId val id: String = "",
    val userId: String = "",
    val whiteName: String = "White",
    val blackName: String = "Black",
    val eventName: String = "Staunton Match",
    val siteName: String = "Staunton Android",
    val datePlayed: String = "",
    val result: String = "*",
    val termination: String = "",
    val ecoCode: String = "",
    val openingName: String = "",
    val pgn: String = "",
    val finalFen: String = "",
    val moveCount: Long = 0L,
    val engineName: String = "",
    val playerSide: String = "WHITE", // "WHITE", "BLACK", "BOTH"
    val analyzed: Boolean = false,
    val whiteAccuracy: Double? = null,
    val blackAccuracy: Double? = null,
    val evalsCp: List<Long>? = null,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> {
        val safeResult = if (result in VALID_RESULTS) result else "*"
        val safeSide = if (playerSide in VALID_SIDES) playerSide else "WHITE"
        val raw = mutableMapOf<String, Any?>(
            "userId" to uid,
            "whiteName" to whiteName.ifBlank { "White" }.take(80),
            "blackName" to blackName.ifBlank { "Black" }.take(80),
            "eventName" to eventName.take(100),
            "siteName" to siteName.take(100),
            "datePlayed" to datePlayed.take(20),
            "result" to safeResult,
            "termination" to termination.take(60),
            "ecoCode" to ecoCode.take(10),
            "openingName" to openingName.take(120),
            "pgn" to pgn.ifBlank { "*" }.take(50000),
            "finalFen" to finalFen.take(200),
            "moveCount" to moveCount.coerceIn(0L, 1000L),
            "engineName" to engineName.take(100),
            "playerSide" to safeSide,
            "analyzed" to analyzed,
            "whiteAccuracy" to whiteAccuracy?.coerceIn(0.0, 100.0),
            "blackAccuracy" to blackAccuracy?.coerceIn(0.0, 100.0),
            "evalsCp" to evalsCp?.take(600),
            "notes" to notes.take(2000),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }

    companion object {
        val VALID_RESULTS = setOf("1-0", "0-1", "1/2-1/2", "*")
        val VALID_SIDES = setOf("WHITE", "BLACK", "BOTH")
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
