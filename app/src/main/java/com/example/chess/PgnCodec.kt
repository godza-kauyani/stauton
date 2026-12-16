package com.example.chess

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ParsedPgnGame(
    val tags: Map<String, String>,
    val startFen: String,
    val moves: List<MoveRecord>,
    val result: String
)

object PgnCodec {
    fun todayPgnDate(): String =
        SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date())

    fun export(
        tags: Map<String, String>,
        moves: List<MoveRecord>,
        result: String,
        startFen: String = ChessPosition.START_FEN,
        includeEvals: Boolean = true
    ): String {
        val sb = StringBuilder()
        val orderedKeys = listOf("Event", "Site", "Date", "Round", "White", "Black", "Result", "ECO", "Opening")
        val allTags = linkedMapOf(
            "Event" to (tags["Event"] ?: "Staunton Match"),
            "Site" to (tags["Site"] ?: "Staunton Android"),
            "Date" to (tags["Date"] ?: todayPgnDate()),
            "Round" to (tags["Round"] ?: "1"),
            "White" to (tags["White"] ?: "White"),
            "Black" to (tags["Black"] ?: "Black"),
            "Result" to result
        )
        tags["ECO"]?.takeIf { it.isNotBlank() }?.let { allTags["ECO"] = it }
        tags["Opening"]?.takeIf { it.isNotBlank() }?.let { allTags["Opening"] = it }
        for ((k, v) in tags) {
            if (k !in orderedKeys && v.isNotBlank()) allTags[k] = v
        }
        if (startFen != ChessPosition.START_FEN) {
            allTags["SetUp"] = "1"
            allTags["FEN"] = startFen
        }

        for ((k, v) in allTags) {
            val escaped = v.replace("\\", "\\\\").replace("\"", "\\\"")
            sb.append('[').append(k).append(" \"").append(escaped).append("\"]\n")
        }
        sb.append('\n')

        val tokens = mutableListOf<String>()
        val startPos = ChessPosition.fromFen(startFen) ?: ChessPosition.initial()
        var moveNum = startPos.fullMoveNumber
        var whiteTurn = startPos.sideToMove == PieceColor.WHITE
        var forceBlackNumber = !whiteTurn

        for (rec in moves) {
            if (whiteTurn) {
                tokens.add("$moveNum.")
            } else if (forceBlackNumber) {
                tokens.add("$moveNum...")
                forceBlackNumber = false
            }
            val symbol = rec.classification?.symbol?.takeIf { it in listOf("?!", "?", "??") } ?: ""
            tokens.add(rec.san + symbol)
            if (includeEvals && (rec.evalCp != null || rec.mateIn != null)) {
                val evalTag = when {
                    rec.mateIn != null -> "#${rec.mateIn}"
                    else -> String.format(Locale.US, "%.2f", (rec.evalCp ?: 0) / 100.0)
                }
                tokens.add("{[%eval $evalTag]}")
                if (whiteTurn) forceBlackNumber = true
            }
            if (!rec.comment.isNullOrBlank()) {
                val safe = rec.comment.replace("{", "(").replace("}", ")")
                tokens.add("{$safe}")
                if (whiteTurn) forceBlackNumber = true
            }
            if (!whiteTurn) moveNum++
            whiteTurn = !whiteTurn
        }
        tokens.add(result)

        // Wrap to ~78 characters per line
        var lineLen = 0
        for (token in tokens) {
            if (lineLen > 0 && lineLen + 1 + token.length > 78) {
                sb.append('\n')
                lineLen = 0
            } else if (lineLen > 0) {
                sb.append(' ')
                lineLen++
            }
            sb.append(token)
            lineLen += token.length
        }
        sb.append('\n')
        return sb.toString()
    }

    fun parse(rawInput: String): Result<ParsedPgnGame> {
        return try {
            val text = rawInput.removePrefix("\uFEFF").replace("\r\n", "\n").trim()
            if (text.isBlank()) return Result.failure(IllegalArgumentException("PGN text is empty"))

            val tags = linkedMapOf<String, String>()
            val tagRegex = Regex("""^\s*\[([A-Za-z0-9_]+)\s+"((?:\\.|[^"\\])*)"\]\s*$""")
            val bodyLines = mutableListOf<String>()
            var inBody = false
            for (line in text.lines()) {
                val match = tagRegex.matchEntire(line)
                if (!inBody && match != null) {
                    val key = match.groupValues[1]
                    val value = match.groupValues[2].replace("\\\"", "\"").replace("\\\\", "\\")
                    tags[key] = value
                } else {
                    if (line.isNotBlank()) inBody = true
                    if (inBody) bodyLines.add(line)
                }
            }

            val startFen = tags["FEN"]?.takeIf { it.isNotBlank() } ?: ChessPosition.START_FEN
            var pos = ChessPosition.fromFen(startFen)
                ?: return Result.failure(IllegalArgumentException("Invalid FEN header in PGN"))

            val body = stripAnnotations(bodyLines.joinToString("\n"))
            val rawTokens = body.split(Regex("\\s+")).filter { it.isNotBlank() }

            val moves = mutableListOf<MoveRecord>()
            var result = tags["Result"]?.takeIf { it in RESULT_TOKENS } ?: "*"
            var ply = 1

            for (raw in rawTokens) {
                var tok = raw.trim()
                if (tok.isEmpty()) continue
                if (tok in RESULT_TOKENS) {
                    result = tok
                    break
                }
                if (tok.startsWith("$")) continue // NAG
                // Strip leading move numbers like "1.", "12...", "1.e4"
                tok = tok.replace(Regex("^\\d+\\.+"), "")
                if (tok.isEmpty() || tok == "...") continue
                if (tok in RESULT_TOKENS) {
                    result = tok
                    break
                }

                val move = pos.parseSanMove(tok)
                    ?: pos.parseUciMove(tok)
                    ?: return Result.failure(IllegalArgumentException("Illegal or unrecognized move '$tok' at ply $ply"))
                val san = pos.moveToSan(move)
                val captured = pos.capturedPieceFor(move)
                pos = pos.makeMove(move)
                moves.add(
                    MoveRecord(
                        ply = ply,
                        move = move,
                        san = san,
                        fenAfter = pos.toFen(),
                        captured = captured
                    )
                )
                ply++
            }

            Result.success(ParsedPgnGame(tags, startFen, moves, result))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun stripAnnotations(body: String): String {
        val sb = StringBuilder(body.length)
        var i = 0
        var braceDepth = 0
        var parenDepth = 0
        while (i < body.length) {
            val ch = body[i]
            when {
                ch == ';' && braceDepth == 0 && parenDepth == 0 -> {
                    while (i < body.length && body[i] != '\n') i++
                    sb.append(' ')
                }
                ch == '{' && parenDepth == 0 -> {
                    braceDepth++
                    sb.append(' ')
                }
                ch == '}' && parenDepth == 0 && braceDepth > 0 -> {
                    braceDepth--
                    sb.append(' ')
                }
                ch == '(' && braceDepth == 0 -> {
                    parenDepth++
                    sb.append(' ')
                }
                ch == ')' && braceDepth == 0 && parenDepth > 0 -> {
                    parenDepth--
                    sb.append(' ')
                }
                braceDepth == 0 && parenDepth == 0 -> sb.append(ch)
            }
            i++
        }
        return sb.toString()
    }

    private val RESULT_TOKENS = setOf("1-0", "0-1", "1/2-1/2", "*")
}
