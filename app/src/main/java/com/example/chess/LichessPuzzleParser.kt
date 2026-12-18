package com.example.chess

import java.util.Locale

data class LichessThemeOption(
    val key: String,   // Lichess API angle / database theme tag (or "daily" / "mix")
    val label: String  // Clean UI label
)

enum class PuzzleDifficulty(val label: String, val apiValue: String, val minDelta: Int, val maxDelta: Int) {
    EASIER("Easier", "easier", -450, -80),
    NORMAL("Matched", "normal", -220, 220),
    HARDER("Harder", "harder", 80, 450);
}

/**
 * Lightweight unexpanded row parsed from `lichess_db_puzzle.csv` for fast streaming inserts
 * into Room SQLite (full chess move legality/SAN expansion runs only when puzzles are loaded).
 */
data class RawPuzzleRow(
    val id: String,
    val fen: String,
    val moves: String,
    val rating: Int,
    val popularity: Int,
    val plays: Int,
    val themesPadded: String,
    val gameUrl: String,
    val openingTags: String,
    val bucket: Int
)

/**
 * Pure-Kotlin helpers for converting Lichess puzzle API payloads, Lichess/chess-puzzles rows,
 * and official lichess_db_puzzle CSV lines into strictly validated [ChessPuzzle] objects.
 */
object LichessPuzzleParser {

    val themeOptions: List<LichessThemeOption> = listOf(
        LichessThemeOption("mix", "Mix"),
        LichessThemeOption("daily", "Daily"),
        LichessThemeOption("mateIn1", "Mate in 1"),
        LichessThemeOption("mateIn2", "Mate in 2"),
        LichessThemeOption("mateIn3", "Mate in 3"),
        LichessThemeOption("backRankMate", "Back Rank"),
        LichessThemeOption("fork", "Fork"),
        LichessThemeOption("pin", "Pin"),
        LichessThemeOption("skewer", "Skewer"),
        LichessThemeOption("discoveredAttack", "Discovery"),
        LichessThemeOption("sacrifice", "Sacrifice"),
        LichessThemeOption("deflection", "Deflection"),
        LichessThemeOption("attraction", "Attraction"),
        LichessThemeOption("smotheredMate", "Smothered"),
        LichessThemeOption("hangingPiece", "Hanging Piece"),
        LichessThemeOption("trappedPiece", "Trapped Piece"),
        LichessThemeOption("promotion", "Promotion"),
        LichessThemeOption("quietMove", "Quiet Move"),
        LichessThemeOption("endgame", "Endgame"),
        LichessThemeOption("middlegame", "Middlegame"),
        LichessThemeOption("opening", "Opening"),
        LichessThemeOption("crushing", "Crushing")
    )

    private val themeDisplayNames: Map<String, String> = mapOf(
        "mix" to "Mixed Tactics",
        "daily" to "Daily Puzzle",
        "advancedPawn" to "Advanced Pawn",
        "advantage" to "Advantage",
        "anastasiaMate" to "Anastasia's Mate",
        "arabianMate" to "Arabian Mate",
        "attackingF2F7" to "Attacking f2/f7",
        "attraction" to "Attraction",
        "backRankMate" to "Back Rank Mate",
        "bishopEndgame" to "Bishop Endgame",
        "bodenMate" to "Boden's Mate",
        "capturingDefender" to "Capture Defender",
        "castling" to "Castling",
        "clearance" to "Clearance",
        "crushing" to "Crushing",
        "defensiveMove" to "Defensive Move",
        "deflection" to "Deflection",
        "discoveredAttack" to "Discovered Attack",
        "doubleBishopMate" to "Double Bishop Mate",
        "doubleCheck" to "Double Check",
        "dovetailMate" to "Dovetail Mate",
        "enPassant" to "En Passant",
        "endgame" to "Endgame",
        "equality" to "Equality",
        "exposedKing" to "Exposed King",
        "fork" to "Fork",
        "hangingPiece" to "Hanging Piece",
        "hookMate" to "Hook Mate",
        "interference" to "Interference",
        "intermezzo" to "Intermezzo",
        "killBoxMate" to "Kill Box Mate",
        "kingsideAttack" to "Kingside Attack",
        "knightEndgame" to "Knight Endgame",
        "long" to "Long",
        "master" to "Master Game",
        "masterVsMaster" to "Master vs Master",
        "mate" to "Checkmate",
        "mateIn1" to "Mate in 1",
        "mateIn2" to "Mate in 2",
        "mateIn3" to "Mate in 3",
        "mateIn4" to "Mate in 4",
        "mateIn5" to "Mate in 5+",
        "middlegame" to "Middlegame",
        "oneMove" to "One Move",
        "opening" to "Opening",
        "pawnEndgame" to "Pawn Endgame",
        "pin" to "Pin",
        "promotion" to "Promotion",
        "queenEndgame" to "Queen Endgame",
        "queenRookEndgame" to "Queen & Rook",
        "queensideAttack" to "Queenside Attack",
        "quietMove" to "Quiet Move",
        "rookEndgame" to "Rook Endgame",
        "sacrifice" to "Sacrifice",
        "short" to "Short",
        "skewer" to "Skewer",
        "smotheredMate" to "Smothered Mate",
        "superGM" to "Super GM",
        "trappedPiece" to "Trapped Piece",
        "underPromotion" to "Underpromotion",
        "veryLong" to "Very Long",
        "vukovicMate" to "Vukovic Mate",
        "xRayAttack" to "X-Ray Attack",
        "zugzwang" to "Zugzwang"
    )

    private val genericTags = setOf(
        "short", "long", "veryLong", "oneMove", "advantage", "crushing",
        "equality", "middlegame", "opening", "endgame", "master", "masterVsMaster", "superGM"
    )

    fun formatThemeTag(tag: String): String {
        themeDisplayNames[tag]?.let { return it }
        if (tag.isBlank()) return "Tactic"
        val spaced = tag.replace(Regex("([a-z])([A-Z0-9])"), "$1 $2").replace('_', ' ')
        return spaced.replaceFirstChar { it.titlecase(Locale.US) }
    }

    fun formatOpening(rawTags: List<String>): String? {
        val best = rawTags.maxByOrNull { it.length }?.takeIf { it.isNotBlank() } ?: return null
        return best.replace('_', ' ').trim()
    }

    fun formatPlays(plays: Int): String = when {
        plays >= 1_000_000 -> String.format(Locale.US, "%.1fM plays", plays / 1_000_000.0)
        plays >= 1_000 -> String.format(Locale.US, "%.1fk plays", plays / 1_000.0)
        plays > 0 -> "$plays plays"
        else -> ""
    }

    fun formatCount(count: Int): String = String.format(Locale.US, "%,d", count)

    fun formatBytes(bytes: Long): String = when {
        bytes >= 1_000_000_000L -> String.format(Locale.US, "%.2f GB", bytes / 1_000_000_000.0)
        bytes >= 1_000_000L -> String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0)
        bytes >= 1_000L -> String.format(Locale.US, "%.0f KB", bytes / 1_000.0)
        bytes > 0L -> "$bytes B"
        else -> "0 B"
    }

    fun computeBucket(id: String): Int = ((id.hashCode().toLong() and 0x7fffffffL) % 100L).toInt()

    fun normalizeThemesForStorage(rawThemes: String): String {
        val cleaned = rawThemes.trim()
        if (cleaned.isEmpty()) return " "
        val sb = StringBuilder(cleaned.length + 2)
        sb.append(' ')
        var prevSpace = true
        for (ch in cleaned) {
            if (ch.isWhitespace()) {
                if (!prevSpace) {
                    sb.append(' ')
                    prevSpace = true
                }
            } else {
                sb.append(ch)
                prevSpace = false
            }
        }
        if (!prevSpace) sb.append(' ')
        return sb.toString()
    }

    fun extractPuzzleId(rawInput: String): String? {
        val cleaned = rawInput.trim()
            .substringAfter("/training/", rawInput.trim())
            .removePrefix("#")
            .substringBefore('?')
            .substringBefore('#')
            .trim()
        return cleaned.takeIf { it.matches(Regex("^[A-Za-z0-9]{2,16}$")) }
    }

    /**
     * Fast, allocation-light parser for streaming `lichess_db_puzzle.csv` rows into SQLite.
     * Uses zero regex on unquoted lines and performs structural sanity checks so full move
     * legality validation can run lazily on the small batch of displayed puzzles.
     */
    fun parseCsvLineFast(line: String): RawPuzzleRow? {
        val len = line.length
        if (len < 24) return null
        if (line.startsWith("PuzzleId", ignoreCase = true)) return null

        val cols: Array<String>
        val colCount: Int
        if (line.indexOf('"') < 0) {
            cols = Array(11) { "" }
            var start = 0
            var idx = 0
            while (idx < 10) {
                val comma = line.indexOf(',', start)
                if (comma < 0) break
                cols[idx++] = line.substring(start, comma)
                start = comma + 1
            }
            cols[idx++] = if (start <= len) line.substring(start).trimEnd('\r') else ""
            colCount = idx
        } else {
            val split = splitCsv(line.trim())
            colCount = split.size.coerceAtMost(11)
            cols = Array(11) { if (it < split.size) split[it] else "" }
        }
        if (colCount < 8) return null

        val id = cols[0].trim()
        if (id.length !in 2..16) return null

        val fen = cols[1].trim()
        var slashes = 0
        for (ch in fen) if (ch == '/') slashes++
        if (slashes != 7 || fen.indexOf(' ') < 15) return null

        val moves = cols[2].trim()
        val firstSpace = moves.indexOf(' ')
        if (firstSpace !in 4..5 || moves.length - firstSpace - 1 < 4) return null

        val rating = cols[3].trim().toIntOrNull() ?: return null
        if (rating !in 200..4000) return null

        val popularity = cols[5].trim().toIntOrNull() ?: 0
        val plays = cols[6].trim().toIntOrNull()?.coerceAtLeast(0) ?: 0
        val themesPadded = normalizeThemesForStorage(cols[7])
        val gameUrl = cols[8].trim()
        val openingTags = cols[9].trim()

        return RawPuzzleRow(
            id = id,
            fen = fen,
            moves = moves,
            rating = rating,
            popularity = popularity,
            plays = plays,
            themesPadded = themesPadded,
            gameUrl = gameUrl,
            openingTags = openingTags,
            bucket = computeBucket(id)
        )
    }

    fun matchesTheme(puzzle: ChessPuzzle, themeKey: String): Boolean {
        if (themeKey == "mix") return true
        if (themeKey == "daily") return puzzle.isDaily
        return puzzle.themes.any { it.equals(themeKey, ignoreCase = true) }
    }

    /**
     * Parses a single line of the official Lichess CSV database:
     * PuzzleId,FEN,Moves,Rating,RatingDeviation,Popularity,NbPlays,Themes,GameUrl[,OpeningTags[,DailyDate]]
     */
    fun parseCsvLine(line: String): ChessPuzzle? {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("PuzzleId", ignoreCase = true)) return null
        val cols = splitCsv(trimmed)
        if (cols.size < 8) return null
        val id = cols[0].trim()
        val preFen = cols[1].trim()
        val moves = cols[2].trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val rating = cols[3].trim().toIntOrNull() ?: return null
        val popularity = cols.getOrNull(5)?.trim()?.toIntOrNull()
        val plays = cols.getOrNull(6)?.trim()?.toIntOrNull() ?: 0
        val themes = cols[7].trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val gameUrl = cols.getOrNull(8)?.trim()?.takeIf { it.isNotBlank() }
        val openingTags = cols.getOrNull(9)?.trim()?.split(Regex("\\s+"))?.filter { it.isNotBlank() }.orEmpty()
        val isDaily = !cols.getOrNull(10).isNullOrBlank()
        return fromDatabaseRow(
            id = id,
            preSetupFen = preFen,
            allMovesUci = moves,
            rating = rating,
            popularity = popularity,
            plays = plays,
            themes = themes,
            gameUrl = gameUrl,
            openingTags = openingTags,
            isDaily = isDaily
        )
    }

    fun toCacheCsvLine(puzzle: ChessPuzzle): String? {
        val preFen = puzzle.preSetupFen ?: return null
        val setup = puzzle.setupMoveUci ?: return null
        val allMoves = (listOf(setup) + puzzle.solutionUci).joinToString(" ")
        val themes = puzzle.themes.joinToString(" ")
        val opening = puzzle.opening?.replace(' ', '_').orEmpty()
        val gameUrl = puzzle.gameUrl.orEmpty()
        val dailyFlag = if (puzzle.isDaily) "1" else ""
        val pop = puzzle.popularity?.toString().orEmpty()
        return listOf(
            puzzle.id, preFen, allMoves, puzzle.rating.toString(), "75",
            pop, puzzle.plays.toString(), themes, gameUrl, opening, dailyFlag
        ).joinToString(",") { escapeCsv(it) }
    }

    /**
     * Converts a Lichess database row (where [preSetupFen] is BEFORE the opponent's blunder [allMovesUci][0])
     * into a validated [ChessPuzzle].
     */
    fun fromDatabaseRow(
        id: String,
        preSetupFen: String,
        allMovesUci: List<String>,
        rating: Int,
        popularity: Int? = null,
        plays: Int = 0,
        themes: List<String> = emptyList(),
        gameUrl: String? = null,
        openingTags: List<String> = emptyList(),
        isDaily: Boolean = false
    ): ChessPuzzle? {
        if (id.isBlank() || allMovesUci.size < 2) return null
        val prePos = ChessPosition.fromFen(preSetupFen) ?: return null
        val setupMove = prePos.parseUciMove(allMovesUci[0]) ?: return null
        val startPos = prePos.makeMove(setupMove)
        val solution = allMovesUci.drop(1)
        return buildValidatedPuzzle(
            id = id,
            startPos = startPos,
            preSetupFen = preSetupFen,
            setupMoveUci = setupMove.toUci(),
            solutionUci = solution,
            rating = rating,
            popularity = popularity,
            plays = plays,
            themes = themes,
            gameUrl = gameUrl,
            opening = formatOpening(openingTags),
            playersSummary = null,
            isDaily = isDaily
        )
    }

    /**
     * Converts a Lichess API response (`/api/puzzle/daily`, `/api/puzzle/next`, `/api/puzzle/{id}`,
     * `/api/puzzle/batch/{angle}`) into a validated [ChessPuzzle].
     * Automatically resolves `initialPly` indexing against `solution[0]` legality so there are never
     * off-by-one ply bugs across endpoints.
     */
    fun fromApiPayload(
        id: String,
        pgn: String,
        initialPly: Int?,
        explicitFen: String?,
        solutionUci: List<String>,
        rating: Int,
        plays: Int = 0,
        themes: List<String> = emptyList(),
        gameId: String? = null,
        playersSummary: String? = null,
        isDaily: Boolean = false
    ): ChessPuzzle? {
        if (id.isBlank() || solutionUci.isEmpty()) return null
        val firstUci = solutionUci.first()

        var resolvedStart: ChessPosition? = null
        var preSetupFen: String? = null
        var setupMoveUci: String? = null

        if (pgn.isNotBlank()) {
            val parsed = PgnCodec.parse(pgn).getOrNull()
            val moves = parsed?.moves.orEmpty()
            if (moves.isNotEmpty()) {
                val candidates = linkedSetOf<Int>()
                if (initialPly != null) {
                    candidates.add(initialPly + 1) // Standard Lichess 0-indexed initialPly
                    candidates.add(initialPly)     // Defensive 1-indexed fallback
                }
                candidates.add(moves.size)         // Some daily payloads end right at the trigger move

                for (count in candidates) {
                    if (count in 1..moves.size) {
                        val posAfter = ChessPosition.fromFen(moves[count - 1].fenAfter) ?: continue
                        if (posAfter.parseUciMove(firstUci) != null) {
                            resolvedStart = posAfter
                            preSetupFen = if (count >= 2) moves[count - 2].fenAfter else parsed?.startFen ?: ChessPosition.START_FEN
                            setupMoveUci = moves[count - 1].move.toUci()
                            break
                        }
                    }
                }
            }
        }

        if (resolvedStart == null && !explicitFen.isNullOrBlank()) {
            val fenPos = ChessPosition.fromFen(explicitFen)
            if (fenPos != null && fenPos.parseUciMove(firstUci) != null) {
                resolvedStart = fenPos
            }
        }

        val startPos = resolvedStart ?: return null
        val gameUrl = gameId?.takeIf { it.isNotBlank() }?.let { "https://lichess.org/$it" }
        return buildValidatedPuzzle(
            id = id,
            startPos = startPos,
            preSetupFen = preSetupFen,
            setupMoveUci = setupMoveUci,
            solutionUci = solutionUci,
            rating = rating,
            popularity = null,
            plays = plays,
            themes = themes,
            gameUrl = gameUrl,
            opening = null,
            playersSummary = playersSummary,
            isDaily = isDaily
        )
    }

    private fun buildValidatedPuzzle(
        id: String,
        startPos: ChessPosition,
        preSetupFen: String?,
        setupMoveUci: String?,
        solutionUci: List<String>,
        rating: Int,
        popularity: Int?,
        plays: Int,
        themes: List<String>,
        gameUrl: String?,
        opening: String?,
        playersSummary: String?,
        isDaily: Boolean
    ): ChessPuzzle? {
        var cur = startPos
        val sanTokens = mutableListOf<String>()
        for (uci in solutionUci) {
            val move = cur.parseUciMove(uci) ?: return null
            val byWhite = cur.sideToMove == PieceColor.WHITE
            val prefix = when {
                byWhite -> "${cur.fullMoveNumber}."
                sanTokens.isEmpty() -> "${cur.fullMoveNumber}..."
                else -> ""
            }
            sanTokens.add(prefix + cur.moveToSan(move))
            cur = cur.makeMove(move)
        }
        val endsInMate = cur.status() == GameStatus.CHECKMATE
        val primaryTag = themes.firstOrNull { it !in genericTags } ?: themes.firstOrNull() ?: "tactic"
        val primaryLabel = formatThemeTag(primaryTag)
        val firstMove = startPos.parseUciMove(solutionUci.first())
        val firstPiece = firstMove?.let { startPos.pieceAt(it.from)?.type }
        val pieceName = when (firstPiece) {
            PieceType.KING -> "king"
            PieceType.QUEEN -> "queen"
            PieceType.ROOK -> "rook"
            PieceType.BISHOP -> "bishop"
            PieceType.KNIGHT -> "knight"
            PieceType.PAWN -> "pawn"
            null -> "piece"
        }
        val fromSq = solutionUci.first().take(2)
        val hintText = if (endsInMate) {
            "Look for a forcing move with your $pieceName on $fromSq leading to checkmate."
        } else {
            "Inspect $pieceName on $fromSq — theme: $primaryLabel."
        }
        val explanation = "Best line: ${sanTokens.joinToString(" ")}."
        val title = if (isDaily) "Daily Puzzle" else "Lichess #$id"

        return ChessPuzzle(
            id = id,
            title = title,
            fen = startPos.toFen(),
            solutionUci = solutionUci,
            rating = rating.coerceIn(400, 3500),
            theme = primaryLabel,
            hint = hintText,
            explanation = explanation,
            endsInCheckmate = endsInMate,
            setupMoveUci = setupMoveUci,
            preSetupFen = preSetupFen,
            themes = if (themes.isEmpty()) listOf("mix") else themes,
            plays = plays,
            popularity = popularity,
            opening = opening,
            gameUrl = gameUrl ?: "https://lichess.org/training/$id",
            playersSummary = playersSummary,
            isDaily = isDaily,
            source = "Lichess"
        )
    }

    private fun splitCsv(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    cur.append('"'); i++
                }
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    out.add(cur.toString()); cur.clear()
                }
                else -> cur.append(ch)
            }
            i++
        }
        out.add(cur.toString())
        return out
    }

    private fun escapeCsv(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' }) {
            "\"${value.replace("\"", "\"\"")}\""
        } else value
}
