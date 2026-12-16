package com.example.chess

import kotlin.math.abs

class ChessPosition(
    val board: Array<Piece?>,
    val sideToMove: PieceColor = PieceColor.WHITE,
    val castling: CastlingRights = CastlingRights(),
    val enPassantSquare: Int? = null,
    val halfMoveClock: Int = 0,
    val fullMoveNumber: Int = 1
) {
    fun pieceAt(sq: Int): Piece? = if (sq in 0..63) board[sq] else null

    fun findKing(color: PieceColor): Int {
        for (i in 0..63) {
            val p = board[i]
            if (p != null && p.color == color && p.type == PieceType.KING) return i
        }
        return -1
    }

    fun isInCheck(color: PieceColor = sideToMove): Boolean {
        val kingSq = findKing(color)
        if (kingSq < 0) return false
        return isSquareAttacked(kingSq, color.opposite())
    }

    fun isSquareAttacked(square: Int, byColor: PieceColor): Boolean {
        val file = Squares.fileOf(square)
        val rank = Squares.rankOf(square)

        // Pawn attacks
        val pawnSourceRank = if (byColor == PieceColor.WHITE) rank + 1 else rank - 1
        if (pawnSourceRank in 0..7) {
            if (file - 1 >= 0) {
                val p = board[Squares.of(file - 1, pawnSourceRank)]
                if (p != null && p.color == byColor && p.type == PieceType.PAWN) return true
            }
            if (file + 1 <= 7) {
                val p = board[Squares.of(file + 1, pawnSourceRank)]
                if (p != null && p.color == byColor && p.type == PieceType.PAWN) return true
            }
        }

        // Knight attacks
        for (offset in KNIGHT_OFFSETS) {
            val nf = file + offset[0]
            val nr = rank + offset[1]
            if (Squares.isValid(nf, nr)) {
                val p = board[Squares.of(nf, nr)]
                if (p != null && p.color == byColor && p.type == PieceType.KNIGHT) return true
            }
        }

        // King attacks
        for (offset in KING_OFFSETS) {
            val kf = file + offset[0]
            val kr = rank + offset[1]
            if (Squares.isValid(kf, kr)) {
                val p = board[Squares.of(kf, kr)]
                if (p != null && p.color == byColor && p.type == PieceType.KING) return true
            }
        }

        // Orthogonal (rook / queen)
        for (dir in ORTHO_DIRS) {
            var cf = file + dir[0]
            var cr = rank + dir[1]
            while (Squares.isValid(cf, cr)) {
                val p = board[Squares.of(cf, cr)]
                if (p != null) {
                    if (p.color == byColor && (p.type == PieceType.ROOK || p.type == PieceType.QUEEN)) {
                        return true
                    }
                    break
                }
                cf += dir[0]
                cr += dir[1]
            }
        }

        // Diagonal (bishop / queen)
        for (dir in DIAG_DIRS) {
            var cf = file + dir[0]
            var cr = rank + dir[1]
            while (Squares.isValid(cf, cr)) {
                val p = board[Squares.of(cf, cr)]
                if (p != null) {
                    if (p.color == byColor && (p.type == PieceType.BISHOP || p.type == PieceType.QUEEN)) {
                        return true
                    }
                    break
                }
                cf += dir[0]
                cr += dir[1]
            }
        }

        return false
    }

    fun generateLegalMoves(fromSquare: Int? = null): List<ChessMove> {
        val pseudo = mutableListOf<ChessMove>()
        if (fromSquare != null) {
            val p = pieceAt(fromSquare)
            if (p != null && p.color == sideToMove) {
                addPseudoMovesForSquare(fromSquare, p, pseudo)
            }
        } else {
            for (sq in 0..63) {
                val p = board[sq] ?: continue
                if (p.color == sideToMove) {
                    addPseudoMovesForSquare(sq, p, pseudo)
                }
            }
        }
        return pseudo.filter { move -> !makeMove(move).isInCheck(sideToMove) }
    }

    private fun addPseudoMovesForSquare(sq: Int, piece: Piece, out: MutableList<ChessMove>) {
        val file = Squares.fileOf(sq)
        val rank = Squares.rankOf(sq)
        val enemy = piece.color.opposite()

        when (piece.type) {
            PieceType.PAWN -> {
                val dir = if (piece.color == PieceColor.WHITE) -1 else 1
                val startRank = if (piece.color == PieceColor.WHITE) 6 else 1
                val promoRank = if (piece.color == PieceColor.WHITE) 0 else 7
                val oneRank = rank + dir
                if (oneRank in 0..7) {
                    val oneSq = Squares.of(file, oneRank)
                    if (board[oneSq] == null) {
                        if (oneRank == promoRank) {
                            for (promo in PieceType.promotionChoices) {
                                out.add(ChessMove(sq, oneSq, promotion = promo))
                            }
                        } else {
                            out.add(ChessMove(sq, oneSq))
                            if (rank == startRank) {
                                val twoSq = Squares.of(file, rank + dir * 2)
                                if (board[twoSq] == null) {
                                    out.add(ChessMove(sq, twoSq))
                                }
                            }
                        }
                    }
                    for (df in intArrayOf(-1, 1)) {
                        val cf = file + df
                        if (cf !in 0..7) continue
                        val capSq = Squares.of(cf, oneRank)
                        val target = board[capSq]
                        if (target != null && target.color == enemy) {
                            if (oneRank == promoRank) {
                                for (promo in PieceType.promotionChoices) {
                                    out.add(ChessMove(sq, capSq, promotion = promo, capture = true))
                                }
                            } else {
                                out.add(ChessMove(sq, capSq, capture = true))
                            }
                        } else if (enPassantSquare == capSq) {
                            out.add(ChessMove(sq, capSq, capture = true, enPassant = true))
                        }
                    }
                }
            }

            PieceType.KNIGHT -> {
                for (offset in KNIGHT_OFFSETS) {
                    val nf = file + offset[0]
                    val nr = rank + offset[1]
                    if (!Squares.isValid(nf, nr)) continue
                    val targetSq = Squares.of(nf, nr)
                    val target = board[targetSq]
                    if (target == null) out.add(ChessMove(sq, targetSq))
                    else if (target.color == enemy) out.add(ChessMove(sq, targetSq, capture = true))
                }
            }

            PieceType.BISHOP -> addSlidingMoves(sq, file, rank, DIAG_DIRS, enemy, out)
            PieceType.ROOK -> addSlidingMoves(sq, file, rank, ORTHO_DIRS, enemy, out)
            PieceType.QUEEN -> {
                addSlidingMoves(sq, file, rank, DIAG_DIRS, enemy, out)
                addSlidingMoves(sq, file, rank, ORTHO_DIRS, enemy, out)
            }

            PieceType.KING -> {
                for (offset in KING_OFFSETS) {
                    val nf = file + offset[0]
                    val nr = rank + offset[1]
                    if (!Squares.isValid(nf, nr)) continue
                    val targetSq = Squares.of(nf, nr)
                    val target = board[targetSq]
                    if (target == null) out.add(ChessMove(sq, targetSq))
                    else if (target.color == enemy) out.add(ChessMove(sq, targetSq, capture = true))
                }
                // Castling
                if (piece.color == PieceColor.WHITE && sq == Squares.E1 && !isSquareAttacked(Squares.E1, PieceColor.BLACK)) {
                    if (castling.whiteKing &&
                        board[Squares.F1] == null && board[Squares.G1] == null &&
                        board[Squares.H1] == Piece(PieceColor.WHITE, PieceType.ROOK) &&
                        !isSquareAttacked(Squares.F1, PieceColor.BLACK) &&
                        !isSquareAttacked(Squares.G1, PieceColor.BLACK)
                    ) {
                        out.add(ChessMove(Squares.E1, Squares.G1, castleKingside = true))
                    }
                    if (castling.whiteQueen &&
                        board[Squares.D1] == null && board[Squares.C1] == null && board[Squares.B1] == null &&
                        board[Squares.A1] == Piece(PieceColor.WHITE, PieceType.ROOK) &&
                        !isSquareAttacked(Squares.D1, PieceColor.BLACK) &&
                        !isSquareAttacked(Squares.C1, PieceColor.BLACK)
                    ) {
                        out.add(ChessMove(Squares.E1, Squares.C1, castleQueenside = true))
                    }
                } else if (piece.color == PieceColor.BLACK && sq == Squares.E8 && !isSquareAttacked(Squares.E8, PieceColor.WHITE)) {
                    if (castling.blackKing &&
                        board[Squares.F8] == null && board[Squares.G8] == null &&
                        board[Squares.H8] == Piece(PieceColor.BLACK, PieceType.ROOK) &&
                        !isSquareAttacked(Squares.F8, PieceColor.WHITE) &&
                        !isSquareAttacked(Squares.G8, PieceColor.WHITE)
                    ) {
                        out.add(ChessMove(Squares.E8, Squares.G8, castleKingside = true))
                    }
                    if (castling.blackQueen &&
                        board[Squares.D8] == null && board[Squares.C8] == null && board[Squares.B8] == null &&
                        board[Squares.A8] == Piece(PieceColor.BLACK, PieceType.ROOK) &&
                        !isSquareAttacked(Squares.D8, PieceColor.WHITE) &&
                        !isSquareAttacked(Squares.C8, PieceColor.WHITE)
                    ) {
                        out.add(ChessMove(Squares.E8, Squares.C8, castleQueenside = true))
                    }
                }
            }
        }
    }

    private fun addSlidingMoves(
        sq: Int,
        file: Int,
        rank: Int,
        dirs: Array<IntArray>,
        enemy: PieceColor,
        out: MutableList<ChessMove>
    ) {
        for (dir in dirs) {
            var cf = file + dir[0]
            var cr = rank + dir[1]
            while (Squares.isValid(cf, cr)) {
                val targetSq = Squares.of(cf, cr)
                val target = board[targetSq]
                if (target == null) {
                    out.add(ChessMove(sq, targetSq))
                } else {
                    if (target.color == enemy) out.add(ChessMove(sq, targetSq, capture = true))
                    break
                }
                cf += dir[0]
                cr += dir[1]
            }
        }
    }

    fun capturedPieceFor(move: ChessMove): Piece? {
        if (move.enPassant) {
            val capSq = Squares.of(Squares.fileOf(move.to), Squares.rankOf(move.from))
            return board[capSq]
        }
        return board[move.to]
    }

    fun makeMove(move: ChessMove): ChessPosition {
        val next = board.copyOf()
        val moving = next[move.from]
            ?: return this
        val captured = capturedPieceFor(move)

        next[move.from] = null
        if (move.enPassant) {
            val capSq = Squares.of(Squares.fileOf(move.to), Squares.rankOf(move.from))
            next[capSq] = null
        }

        val placed = if (move.promotion != null) Piece(moving.color, move.promotion) else moving
        next[move.to] = placed

        if (move.castleKingside) {
            if (moving.color == PieceColor.WHITE) {
                next[Squares.H1] = null
                next[Squares.F1] = Piece(PieceColor.WHITE, PieceType.ROOK)
            } else {
                next[Squares.H8] = null
                next[Squares.F8] = Piece(PieceColor.BLACK, PieceType.ROOK)
            }
        } else if (move.castleQueenside) {
            if (moving.color == PieceColor.WHITE) {
                next[Squares.A1] = null
                next[Squares.D1] = Piece(PieceColor.WHITE, PieceType.ROOK)
            } else {
                next[Squares.A8] = null
                next[Squares.D8] = Piece(PieceColor.BLACK, PieceType.ROOK)
            }
        }

        val newCastling = CastlingRights(
            whiteKing = castling.whiteKing && move.from != Squares.E1 && move.from != Squares.H1 && move.to != Squares.H1,
            whiteQueen = castling.whiteQueen && move.from != Squares.E1 && move.from != Squares.A1 && move.to != Squares.A1,
            blackKing = castling.blackKing && move.from != Squares.E8 && move.from != Squares.H8 && move.to != Squares.H8,
            blackQueen = castling.blackQueen && move.from != Squares.E8 && move.from != Squares.A8 && move.to != Squares.A8
        )

        val newEp = if (moving.type == PieceType.PAWN && abs(Squares.rankOf(move.to) - Squares.rankOf(move.from)) == 2) {
            Squares.of(Squares.fileOf(move.from), (Squares.rankOf(move.from) + Squares.rankOf(move.to)) / 2)
        } else null

        val newHalf = if (moving.type == PieceType.PAWN || captured != null) 0 else halfMoveClock + 1
        val newFull = if (sideToMove == PieceColor.BLACK) fullMoveNumber + 1 else fullMoveNumber

        return ChessPosition(
            board = next,
            sideToMove = sideToMove.opposite(),
            castling = newCastling,
            enPassantSquare = newEp,
            halfMoveClock = newHalf,
            fullMoveNumber = newFull
        )
    }

    fun moveToSan(move: ChessMove, legalMovesCache: List<ChessMove>? = null): String {
        val next = makeMove(move)
        val suffix = when {
            next.isInCheck() && next.generateLegalMoves().isEmpty() -> "#"
            next.isInCheck() -> "+"
            else -> ""
        }
        if (move.castleKingside) return "O-O$suffix"
        if (move.castleQueenside) return "O-O-O$suffix"

        val piece = board[move.from] ?: return move.toUci()
        val sb = StringBuilder()
        if (piece.type != PieceType.PAWN) {
            sb.append(piece.type.sanChar)
            val allLegal = legalMovesCache ?: generateLegalMoves()
            val ambiguous = allLegal.filter { other ->
                other.from != move.from &&
                    other.to == move.to &&
                    board[other.from]?.type == piece.type
            }
            if (ambiguous.isNotEmpty()) {
                val sameFile = ambiguous.any { Squares.fileOf(it.from) == Squares.fileOf(move.from) }
                val sameRank = ambiguous.any { Squares.rankOf(it.from) == Squares.rankOf(move.from) }
                if (!sameFile) {
                    sb.append('a' + Squares.fileOf(move.from))
                } else if (!sameRank) {
                    sb.append('8' - Squares.rankOf(move.from))
                } else {
                    sb.append(Squares.toAlgebraic(move.from))
                }
            }
        } else if (move.capture || move.enPassant) {
            sb.append('a' + Squares.fileOf(move.from))
        }

        if (move.capture || move.enPassant) sb.append('x')
        sb.append(Squares.toAlgebraic(move.to))
        if (move.promotion != null) {
            sb.append('=').append(move.promotion.sanChar)
        }
        sb.append(suffix)
        return sb.toString()
    }

    fun parseUciMove(uci: String): ChessMove? {
        val trimmed = uci.trim().lowercase()
        if (trimmed.length < 4 || trimmed.length > 5) return null
        val from = Squares.fromAlgebraic(trimmed.substring(0, 2)) ?: return null
        val to = Squares.fromAlgebraic(trimmed.substring(2, 4)) ?: return null
        val promo = if (trimmed.length == 5) PieceType.fromChar(trimmed[4]) else null
        return generateLegalMoves(from).firstOrNull { it.to == to && it.promotion == promo }
    }

    fun parseSanMove(rawSan: String): ChessMove? {
        var s = rawSan.trim().trimEnd('+', '#', '!', '?')
        if (s.isEmpty()) return null
        val legal = generateLegalMoves()

        if (s == "O-O" || s == "0-0") return legal.firstOrNull { it.castleKingside }
        if (s == "O-O-O" || s == "0-0-0") return legal.firstOrNull { it.castleQueenside }

        // Check promotion
        var promo: PieceType? = null
        val eqIdx = s.indexOf('=')
        if (eqIdx >= 0 && eqIdx < s.lastIndex) {
            promo = PieceType.fromChar(s[eqIdx + 1])
            s = s.substring(0, eqIdx)
        } else if (s.length >= 3 && s.last() in "QRBN" && s[s.lastIndex - 1] in "18") {
            promo = PieceType.fromChar(s.last())
            s = s.dropLast(1)
        }

        val pieceType = if (s[0] in "KQRBN") {
            val pt = PieceType.fromChar(s[0]) ?: return null
            s = s.substring(1)
            pt
        } else {
            PieceType.PAWN
        }

        s = s.replace("x", "")
        if (s.length < 2) return null
        val target = Squares.fromAlgebraic(s.takeLast(2)) ?: return null
        val disambig = s.dropLast(2)

        return legal.firstOrNull { m ->
            val p = board[m.from] ?: return@firstOrNull false
            if (p.type != pieceType || m.to != target || m.promotion != promo) return@firstOrNull false
            when (disambig.length) {
                0 -> true
                1 -> {
                    val ch = disambig[0]
                    if (ch in 'a'..'h') Squares.fileOf(m.from) == ch - 'a'
                    else if (ch in '1'..'8') Squares.rankOf(m.from) == '8' - ch
                    else false
                }
                2 -> Squares.fromAlgebraic(disambig) == m.from
                else -> false
            }
        }
    }

    fun isInsufficientMaterial(): Boolean {
        val whiteMinors = mutableListOf<Int>()
        val blackMinors = mutableListOf<Int>()
        for (sq in 0..63) {
            val p = board[sq] ?: continue
            when (p.type) {
                PieceType.PAWN, PieceType.ROOK, PieceType.QUEEN -> return false
                PieceType.KING -> Unit
                PieceType.KNIGHT, PieceType.BISHOP -> {
                    if (p.color == PieceColor.WHITE) whiteMinors.add(sq) else blackMinors.add(sq)
                }
            }
        }
        val total = whiteMinors.size + blackMinors.size
        if (total <= 1) return true
        if (total == 2 && whiteMinors.size == 1 && blackMinors.size == 1) {
            val wp = board[whiteMinors[0]]!!
            val bp = board[blackMinors[0]]!!
            if (wp.type == PieceType.BISHOP && bp.type == PieceType.BISHOP) {
                return Squares.isLight(whiteMinors[0]) == Squares.isLight(blackMinors[0])
            }
        }
        return false
    }

    fun status(repetitionCount: Int = 1): GameStatus {
        val inCheck = isInCheck()
        val hasMoves = generateLegalMoves().isNotEmpty()
        return when {
            !hasMoves && inCheck -> GameStatus.CHECKMATE
            !hasMoves -> GameStatus.STALEMATE
            halfMoveClock >= 100 -> GameStatus.DRAW_FIFTY_MOVE
            repetitionCount >= 3 -> GameStatus.DRAW_REPETITION
            isInsufficientMaterial() -> GameStatus.DRAW_INSUFFICIENT_MATERIAL
            inCheck -> GameStatus.CHECK
            else -> GameStatus.IN_PROGRESS
        }
    }

    fun positionKey(): String {
        val sb = StringBuilder(72)
        appendBoardFen(sb)
        sb.append(' ').append(if (sideToMove == PieceColor.WHITE) 'w' else 'b')
        sb.append(' ').append(castling.toFen())
        sb.append(' ').append(enPassantSquare?.let { Squares.toAlgebraic(it) } ?: "-")
        return sb.toString()
    }

    fun toFen(): String = "${positionKey()} $halfMoveClock $fullMoveNumber"

    private fun appendBoardFen(sb: StringBuilder) {
        for (rank in 0..7) {
            var empty = 0
            for (file in 0..7) {
                val p = board[Squares.of(file, rank)]
                if (p == null) {
                    empty++
                } else {
                    if (empty > 0) {
                        sb.append(empty)
                        empty = 0
                    }
                    sb.append(p.toFenChar())
                }
            }
            if (empty > 0) sb.append(empty)
            if (rank < 7) sb.append('/')
        }
    }

    /**
     * Returns (whiteCapturedBlackPieces, blackCapturedWhitePieces, materialDiffWhiteMinusBlackInPawns).
     */
    fun materialSummary(): Triple<List<PieceType>, List<PieceType>, Int> {
        val startCounts = mapOf(
            PieceType.QUEEN to 1,
            PieceType.ROOK to 2,
            PieceType.BISHOP to 2,
            PieceType.KNIGHT to 2,
            PieceType.PAWN to 8
        )
        val whiteCounts = mutableMapOf<PieceType, Int>()
        val blackCounts = mutableMapOf<PieceType, Int>()
        var whiteScore = 0
        var blackScore = 0
        for (p in board) {
            if (p == null || p.type == PieceType.KING) continue
            val pts = when (p.type) {
                PieceType.PAWN -> 1
                PieceType.KNIGHT, PieceType.BISHOP -> 3
                PieceType.ROOK -> 5
                PieceType.QUEEN -> 9
                PieceType.KING -> 0
            }
            if (p.color == PieceColor.WHITE) {
                whiteCounts[p.type] = (whiteCounts[p.type] ?: 0) + 1
                whiteScore += pts
            } else {
                blackCounts[p.type] = (blackCounts[p.type] ?: 0) + 1
                blackScore += pts
            }
        }
        val whiteCaptured = mutableListOf<PieceType>()
        val blackCaptured = mutableListOf<PieceType>()
        for ((type, initial) in startCounts) {
            repeat((initial - (blackCounts[type] ?: 0)).coerceAtLeast(0)) { whiteCaptured.add(type) }
            repeat((initial - (whiteCounts[type] ?: 0)).coerceAtLeast(0)) { blackCaptured.add(type) }
        }
        return Triple(whiteCaptured, blackCaptured, whiteScore - blackScore)
    }

    companion object {
        const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

        private val KNIGHT_OFFSETS = arrayOf(
            intArrayOf(-2, -1), intArrayOf(-2, 1), intArrayOf(-1, -2), intArrayOf(-1, 2),
            intArrayOf(1, -2), intArrayOf(1, 2), intArrayOf(2, -1), intArrayOf(2, 1)
        )
        private val KING_OFFSETS = arrayOf(
            intArrayOf(-1, -1), intArrayOf(0, -1), intArrayOf(1, -1),
            intArrayOf(-1, 0), intArrayOf(1, 0),
            intArrayOf(-1, 1), intArrayOf(0, 1), intArrayOf(1, 1)
        )
        private val ORTHO_DIRS = arrayOf(
            intArrayOf(1, 0), intArrayOf(-1, 0), intArrayOf(0, 1), intArrayOf(0, -1)
        )
        private val DIAG_DIRS = arrayOf(
            intArrayOf(1, 1), intArrayOf(1, -1), intArrayOf(-1, 1), intArrayOf(-1, -1)
        )

        fun initial(): ChessPosition = fromFen(START_FEN)!!

        fun fromFen(fen: String): ChessPosition? {
            val parts = fen.trim().split(Regex("\\s+"))
            if (parts.size < 4) return null
            val ranks = parts[0].split('/')
            if (ranks.size != 8) return null
            val board = arrayOfNulls<Piece>(64)
            for (r in 0..7) {
                var f = 0
                for (ch in ranks[r]) {
                    if (ch in '1'..'8') {
                        f += ch - '0'
                    } else {
                        if (f > 7) return null
                        board[Squares.of(f, r)] = Piece.fromFenChar(ch) ?: return null
                        f++
                    }
                }
                if (f != 8) return null
            }
            val side = when (parts[1]) {
                "w" -> PieceColor.WHITE
                "b" -> PieceColor.BLACK
                else -> return null
            }
            val castling = CastlingRights.fromFen(parts[2])
            val ep = if (parts[3] == "-") null else Squares.fromAlgebraic(parts[3])
            val half = parts.getOrNull(4)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            val full = parts.getOrNull(5)?.toIntOrNull()?.coerceAtLeast(1) ?: 1
            return ChessPosition(board, side, castling, ep, half, full)
        }
    }
}
