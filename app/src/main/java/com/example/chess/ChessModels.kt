package com.example.chess

enum class PieceColor {
    WHITE,
    BLACK;

    fun opposite(): PieceColor = if (this == WHITE) BLACK else WHITE
}

enum class PieceType(
    val materialValue: Int,
    val sanChar: Char,
    val fenChar: Char,
    val whiteFigurine: String,
    val blackFigurine: String,
    val label: String
) {
    PAWN(100, ' ', 'p', "", "", "Pawn"),
    KNIGHT(320, 'N', 'n', "♘", "♞", "Knight"),
    BISHOP(330, 'B', 'b', "♗", "♝", "Bishop"),
    ROOK(500, 'R', 'r', "♖", "♜", "Rook"),
    QUEEN(900, 'Q', 'q', "♕", "♛", "Queen"),
    KING(20000, 'K', 'k', "♔", "♚", "King");

    companion object {
        val promotionChoices = listOf(QUEEN, ROOK, BISHOP, KNIGHT)

        fun fromChar(c: Char): PieceType? = when (c.lowercaseChar()) {
            'p' -> PAWN
            'n' -> KNIGHT
            'b' -> BISHOP
            'r' -> ROOK
            'q' -> QUEEN
            'k' -> KING
            else -> null
        }
    }
}

data class Piece(
    val color: PieceColor,
    val type: PieceType
) {
    fun toFenChar(): Char = if (color == PieceColor.WHITE) type.fenChar.uppercaseChar() else type.fenChar

    companion object {
        fun fromFenChar(c: Char): Piece? {
            val type = PieceType.fromChar(c) ?: return null
            val color = if (c.isUpperCase()) PieceColor.WHITE else PieceColor.BLACK
            return Piece(color, type)
        }
    }
}

/**
 * Square indices 0..63 where 0 = a8 (top-left from White's view), 7 = h8, 56 = a1, 63 = h1.
 */
object Squares {
    const val A8 = 0; const val B8 = 1; const val C8 = 2; const val D8 = 3
    const val E8 = 4; const val F8 = 5; const val G8 = 6; const val H8 = 7
    const val A1 = 56; const val B1 = 57; const val C1 = 58; const val D1 = 59
    const val E1 = 60; const val F1 = 61; const val G1 = 62; const val H1 = 63

    fun rankOf(sq: Int): Int = sq / 8 // 0 = rank 8, 7 = rank 1
    fun fileOf(sq: Int): Int = sq % 8 // 0 = file a, 7 = file h
    fun of(file: Int, rank: Int): Int = rank * 8 + file
    fun isValid(file: Int, rank: Int): Boolean = file in 0..7 && rank in 0..7

    fun isLight(sq: Int): Boolean = (rankOf(sq) + fileOf(sq)) % 2 == 0

    fun toAlgebraic(sq: Int): String {
        val file = ('a' + fileOf(sq))
        val rank = ('8' - rankOf(sq))
        return "$file$rank"
    }

    fun fromAlgebraic(text: String): Int? {
        if (text.length != 2) return null
        val file = text[0].lowercaseChar() - 'a'
        val rank = '8' - text[1]
        if (!isValid(file, rank)) return null
        return of(file, rank)
    }
}

data class ChessMove(
    val from: Int,
    val to: Int,
    val promotion: PieceType? = null,
    val capture: Boolean = false,
    val enPassant: Boolean = false,
    val castleKingside: Boolean = false,
    val castleQueenside: Boolean = false
) {
    fun toUci(): String {
        val base = Squares.toAlgebraic(from) + Squares.toAlgebraic(to)
        return if (promotion != null) base + promotion.fenChar else base
    }
}

data class CastlingRights(
    val whiteKing: Boolean = true,
    val whiteQueen: Boolean = true,
    val blackKing: Boolean = true,
    val blackQueen: Boolean = true
) {
    fun toFen(): String {
        val sb = StringBuilder(4)
        if (whiteKing) sb.append('K')
        if (whiteQueen) sb.append('Q')
        if (blackKing) sb.append('k')
        if (blackQueen) sb.append('q')
        return if (sb.isEmpty()) "-" else sb.toString()
    }

    companion object {
        val NONE = CastlingRights(false, false, false, false)

        fun fromFen(token: String): CastlingRights {
            if (token == "-") return NONE
            return CastlingRights(
                whiteKing = 'K' in token,
                whiteQueen = 'Q' in token,
                blackKing = 'k' in token,
                blackQueen = 'q' in token
            )
        }
    }
}

enum class GameStatus(val isOver: Boolean) {
    IN_PROGRESS(false),
    CHECK(false),
    CHECKMATE(true),
    STALEMATE(true),
    DRAW_INSUFFICIENT_MATERIAL(true),
    DRAW_FIFTY_MOVE(true),
    DRAW_REPETITION(true)
}

enum class MoveClassification(val label: String, val symbol: String, val nag: String) {
    BOOK("Book", "·", ""),
    BEST("Best", "★", ""),
    GOOD("Good", "", ""),
    INACCURACY("Inaccuracy", "?!", "$6"),
    MISTAKE("Mistake", "?", "$2"),
    BLUNDER("Blunder", "??", "$4")
}

data class MoveRecord(
    val ply: Int,
    val move: ChessMove,
    val san: String,
    val fenAfter: String,
    val captured: Piece? = null,
    val evalCp: Int? = null,
    val mateIn: Int? = null,
    val classification: MoveClassification? = null,
    val bestMoveSan: String? = null,
    val comment: String? = null
) {
    val fullMoveNumber: Int get() = (ply + 1) / 2
    val byWhite: Boolean get() = ply % 2 == 1
}

fun formatSanDisplay(san: String, byWhite: Boolean, figurine: Boolean): String {
    if (!figurine || san.isEmpty()) return san
    val first = san[0]
    val type = when (first) {
        'K' -> PieceType.KING
        'Q' -> PieceType.QUEEN
        'R' -> PieceType.ROOK
        'B' -> PieceType.BISHOP
        'N' -> PieceType.KNIGHT
        else -> null
    }
    var result = if (type != null) {
        val glyph = if (byWhite) type.whiteFigurine else type.blackFigurine
        glyph + san.substring(1)
    } else san

    val eqIdx = result.indexOf('=')
    if (eqIdx in 0 until result.lastIndex) {
        val promoType = PieceType.fromChar(result[eqIdx + 1])
        if (promoType != null && promoType != PieceType.PAWN) {
            val glyph = if (byWhite) promoType.whiteFigurine else promoType.blackFigurine
            result = result.substring(0, eqIdx + 1) + glyph + result.substring(eqIdx + 2)
        }
    }
    return result
}
