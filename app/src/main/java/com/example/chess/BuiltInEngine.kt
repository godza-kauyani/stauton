package com.example.chess

import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random
import kotlinx.coroutines.isActive

/**
 * Pure-Kotlin Negamax chess engine with alpha-beta pruning, quiescence search,
 * iterative deepening, MVV-LVA move ordering, and tapered piece-square tables.
 * Serves as the instant built-in engine and graceful fallback for OEX engines.
 */
class BuiltInEngine {
    private var nodesSearched = 0L
    private var deadlineMs = 0L
    private var timedOut = false

    suspend fun search(
        position: ChessPosition,
        options: EngineOptions,
        onInfo: (EngineEvaluation) -> Unit = {}
    ): EngineEvaluation {
        val legal = position.generateLegalMoves()
        if (legal.isEmpty()) {
            val inCheck = position.isInCheck()
            val mate = if (inCheck) {
                if (position.sideToMove == PieceColor.WHITE) -0 else 0
            } else null
            return EngineEvaluation(
                depth = 0,
                scoreCp = if (inCheck) (if (position.sideToMove == PieceColor.WHITE) -2000 else 2000) else 0,
                mateIn = mate,
                engineName = ENGINE_INFO.name
            )
        }
        if (legal.size == 1 && options.skillLevel >= 8) {
            val only = legal[0]
            val eval = evaluate(position.makeMove(only)) * -1
            val whiteCp = if (position.sideToMove == PieceColor.WHITE) eval else -eval
            return EngineEvaluation(
                depth = 1,
                scoreCp = whiteCp,
                nodes = 1,
                pvUci = listOf(only.toUci()),
                bestMoveUci = only.toUci(),
                engineName = ENGINE_INFO.name
            )
        }

        val requestedDepth = if (options.searchDepth <= 0) 4 else options.searchDepth
        val maxDepth = when {
            options.skillLevel <= 3 -> 1
            options.skillLevel <= 7 -> 2
            options.skillLevel <= 13 -> minOf(requestedDepth.coerceIn(2, 4), 3)
            else -> requestedDepth.coerceIn(3, 5)
        }
        val startMs = System.currentTimeMillis()
        deadlineMs = startMs + options.moveTimeMs.coerceIn(120, 4500)
        nodesSearched = 0L
        timedOut = false

        var bestEval = EngineEvaluation(
            depth = 1,
            bestMoveUci = legal[0].toUci(),
            pvUci = listOf(legal[0].toUci()),
            engineName = ENGINE_INFO.name
        )
        var pvMove: ChessMove? = null

        for (depth in 1..maxDepth) {
            if (!coroutineContext.isActive || System.currentTimeMillis() >= deadlineMs) break
            val scoredMoves = mutableListOf<Pair<ChessMove, Int>>()
            val ordered = orderMoves(position, legal, pvMove)
            var alpha = -INF
            val beta = INF
            var currentBest: ChessMove = ordered[0]
            var currentBestScore = -INF

            for (move in ordered) {
                val child = position.makeMove(move)
                val score = -negamax(child, depth - 1, -beta, -alpha, 1)
                if (timedOut) break
                scoredMoves.add(move to score)
                if (score > currentBestScore) {
                    currentBestScore = score
                    currentBest = move
                }
                if (score > alpha) alpha = score
            }
            if (timedOut && depth > 1) break

            pvMove = currentBest
            val chosen = if (options.skillLevel < 18 && scoredMoves.size > 1) {
                applySkillNoise(scoredMoves, options.skillLevel)
            } else {
                currentBest to currentBestScore
            }

            val elapsed = max(1L, System.currentTimeMillis() - startMs)
            val whiteScore = if (position.sideToMove == PieceColor.WHITE) currentBestScore else -currentBestScore
            val mateIn = scoreToMateIn(whiteScore)
            val pv = buildPv(position, currentBest, depth)

            bestEval = EngineEvaluation(
                depth = depth,
                scoreCp = if (mateIn == null) whiteScore else null,
                mateIn = mateIn,
                nodes = nodesSearched,
                nps = (nodesSearched * 1000L) / elapsed,
                pvUci = pv,
                bestMoveUci = chosen.first.toUci(),
                engineName = ENGINE_INFO.name
            )
            onInfo(bestEval)

            if (mateIn != null && abs(mateIn) <= 2) break
        }

        return bestEval
    }

    suspend fun evaluateQuick(position: ChessPosition, depth: Int = 2): EngineEvaluation {
        return search(
            position,
            EngineOptions(skillLevel = 20, searchDepth = depth, moveTimeMs = 220)
        )
    }

    private fun applySkillNoise(scored: List<Pair<ChessMove, Int>>, skill: Int): Pair<ChessMove, Int> {
        val noiseAmp = ((19 - skill) * 28).coerceAtLeast(15)
        val bestScore = scored.maxOf { it.second }
        // Don't throw away mate-in-1 at medium+ skill
        if (skill >= 10 && bestScore > MATE_THRESHOLD) {
            return scored.maxBy { it.second }
        }
        return scored.maxBy { (_, score) ->
            score + Random.nextInt(-noiseAmp, noiseAmp + 1)
        }
    }

    private fun negamax(pos: ChessPosition, depth: Int, alphaInit: Int, beta: Int, ply: Int): Int {
        nodesSearched++
        if (nodesSearched and 2047L == 0L && System.currentTimeMillis() >= deadlineMs) {
            timedOut = true
            return 0
        }
        if (pos.halfMoveClock >= 100 || pos.isInsufficientMaterial()) return 0
        if (depth <= 0) return quiescence(pos, alphaInit, beta, 0)

        val moves = pos.generateLegalMoves()
        if (moves.isEmpty()) {
            return if (pos.isInCheck()) -MATE_SCORE + ply else 0
        }

        val ordered = orderMoves(pos, moves, null)
        var alpha = alphaInit
        var best = -INF
        for (move in ordered) {
            val score = -negamax(pos.makeMove(move), depth - 1, -beta, -alpha, ply + 1)
            if (timedOut) return 0
            if (score > best) best = score
            if (score > alpha) alpha = score
            if (alpha >= beta) break
        }
        return best
    }

    private fun quiescence(pos: ChessPosition, alphaInit: Int, beta: Int, qPly: Int): Int {
        nodesSearched++
        val standPat = evaluate(pos)
        if (qPly >= 4) return standPat
        var alpha = alphaInit
        if (standPat >= beta) return beta
        if (standPat > alpha) alpha = standPat

        val captures = pos.generateLegalMoves().filter { it.capture || it.promotion != null }
        if (captures.isEmpty()) return standPat
        val ordered = orderMoves(pos, captures, null)

        for (move in ordered) {
            val score = -quiescence(pos.makeMove(move), -beta, -alpha, qPly + 1)
            if (score >= beta) return beta
            if (score > alpha) alpha = score
        }
        return alpha
    }

    private fun orderMoves(pos: ChessPosition, moves: List<ChessMove>, pvMove: ChessMove?): List<ChessMove> {
        if (moves.size <= 1) return moves
        return moves.sortedByDescending { m ->
            when {
                pvMove != null && m.from == pvMove.from && m.to == pvMove.to && m.promotion == pvMove.promotion -> 100_000
                m.promotion != null -> 50_000 + m.promotion.materialValue
                m.capture -> {
                    val victim = pos.capturedPieceFor(m)?.type?.materialValue ?: 100
                    val attacker = pos.pieceAt(m.from)?.type?.materialValue ?: 100
                    10_000 + victim * 10 - attacker
                }
                m.castleKingside || m.castleQueenside -> 500
                else -> 0
            }
        }
    }

    private fun buildPv(start: ChessPosition, first: ChessMove, maxPlies: Int): List<String> {
        val pv = mutableListOf(first.toUci())
        var pos = start.makeMove(first)
        repeat((maxPlies - 1).coerceIn(0, 3)) {
            val legal = pos.generateLegalMoves()
            if (legal.isEmpty()) return pv
            val next = legal.minByOrNull { evaluate(pos.makeMove(it)) } ?: return pv
            pv.add(next.toUci())
            pos = pos.makeMove(next)
        }
        return pv
    }

    private fun scoreToMateIn(whiteScore: Int): Int? {
        if (abs(whiteScore) < MATE_THRESHOLD) return null
        val plies = (MATE_SCORE - abs(whiteScore)).coerceAtLeast(1)
        val moves = (plies + 1) / 2
        return if (whiteScore > 0) moves else -moves
    }

    /**
     * Static evaluation from the side-to-move's perspective in centipawns.
     */
    fun evaluate(pos: ChessPosition): Int {
        var score = 0
        var whiteBishops = 0
        var blackBishops = 0
        var nonPawnMaterial = 0

        for (sq in 0..63) {
            val p = pos.board[sq] ?: continue
            if (p.type != PieceType.PAWN && p.type != PieceType.KING) {
                nonPawnMaterial += p.type.materialValue
            }
        }
        val endgame = nonPawnMaterial < 2600

        for (sq in 0..63) {
            val p = pos.board[sq] ?: continue
            val isWhite = p.color == PieceColor.WHITE
            val pstSq = if (isWhite) sq else (7 - Squares.rankOf(sq)) * 8 + Squares.fileOf(sq)
            val pst = when (p.type) {
                PieceType.PAWN -> PST_PAWN[pstSq]
                PieceType.KNIGHT -> PST_KNIGHT[pstSq]
                PieceType.BISHOP -> {
                    if (isWhite) whiteBishops++ else blackBishops++
                    PST_BISHOP[pstSq]
                }
                PieceType.ROOK -> PST_ROOK[pstSq]
                PieceType.QUEEN -> PST_QUEEN[pstSq]
                PieceType.KING -> if (endgame) PST_KING_EG[pstSq] else PST_KING_MG[pstSq]
            }
            val pieceVal = p.type.materialValue + pst
            score += if (isWhite) pieceVal else -pieceVal
        }

        if (whiteBishops >= 2) score += 30
        if (blackBishops >= 2) score -= 30

        return if (pos.sideToMove == PieceColor.WHITE) score else -score
    }

    companion object {
        private const val INF = 1_000_000
        private const val MATE_SCORE = 100_000
        private const val MATE_THRESHOLD = 90_000

        val ENGINE_INFO = ChessEngineInfo(
            id = "builtin_staunton",
            name = "Staunton Classic",
            author = "Built-in Alpha-Beta",
            builtIn = true,
            version = "1.0"
        )

        private val PST_PAWN = intArrayOf(
             0,  0,  0,  0,  0,  0,  0,  0,
            50, 50, 50, 50, 50, 50, 50, 50,
            10, 10, 20, 30, 30, 20, 10, 10,
             5,  5, 10, 27, 27, 10,  5,  5,
             0,  0,  0, 24, 24,  0,  0,  0,
             5, -5,-10,  0,  0,-10, -5,  5,
             5, 10, 10,-22,-22, 10, 10,  5,
             0,  0,  0,  0,  0,  0,  0,  0
        )

        private val PST_KNIGHT = intArrayOf(
            -50,-40,-30,-30,-30,-30,-40,-50,
            -40,-20,  0,  0,  0,  0,-20,-40,
            -30,  0, 12, 16, 16, 12,  0,-30,
            -30,  5, 16, 22, 22, 16,  5,-30,
            -30,  0, 16, 22, 22, 16,  0,-30,
            -30,  5, 12, 16, 16, 12,  5,-30,
            -40,-20,  0,  5,  5,  0,-20,-40,
            -50,-40,-30,-30,-30,-30,-40,-50
        )

        private val PST_BISHOP = intArrayOf(
            -20,-10,-10,-10,-10,-10,-10,-20,
            -10,  0,  0,  0,  0,  0,  0,-10,
            -10,  0,  6, 10, 10,  6,  0,-10,
            -10,  6,  6, 12, 12,  6,  6,-10,
            -10,  0, 12, 12, 12, 12,  0,-10,
            -10, 10, 10, 10, 10, 10, 10,-10,
            -10,  6,  0,  0,  0,  0,  6,-10,
            -20,-10,-10,-10,-10,-10,-10,-20
        )

        private val PST_ROOK = intArrayOf(
             0,  0,  0,  2,  2,  0,  0,  0,
             6, 12, 12, 12, 12, 12, 12,  6,
            -5,  0,  0,  0,  0,  0,  0, -5,
            -5,  0,  0,  0,  0,  0,  0, -5,
            -5,  0,  0,  0,  0,  0,  0, -5,
            -5,  0,  0,  0,  0,  0,  0, -5,
            -5,  0,  0,  0,  0,  0,  0, -5,
             0,  0,  2,  8,  8,  2,  0,  0
        )

        private val PST_QUEEN = intArrayOf(
            -20,-10,-10, -5, -5,-10,-10,-20,
            -10,  0,  0,  0,  0,  0,  0,-10,
            -10,  0,  5,  5,  5,  5,  0,-10,
             -5,  0,  5,  5,  5,  5,  0, -5,
              0,  0,  5,  5,  5,  5,  0, -5,
            -10,  5,  5,  5,  5,  5,  0,-10,
            -10,  0,  5,  0,  0,  0,  0,-10,
            -20,-10,-10, -5, -5,-10,-10,-20
        )

        private val PST_KING_MG = intArrayOf(
            -30,-40,-40,-50,-50,-40,-40,-30,
            -30,-40,-40,-50,-50,-40,-40,-30,
            -30,-40,-40,-50,-50,-40,-40,-30,
            -30,-40,-40,-50,-50,-40,-40,-30,
            -20,-30,-30,-40,-40,-30,-30,-20,
            -10,-20,-20,-20,-20,-20,-20,-10,
             20, 20,  0,  0,  0,  0, 20, 20,
             20, 32, 10,  0,  0, 10, 32, 20
        )

        private val PST_KING_EG = intArrayOf(
            -50,-40,-30,-20,-20,-30,-40,-50,
            -30,-20,-10,  0,  0,-10,-20,-30,
            -30,-10, 20, 30, 30, 20,-10,-30,
            -30,-10, 30, 40, 40, 30,-10,-30,
            -30,-10, 30, 40, 40, 30,-10,-30,
            -30,-10, 20, 30, 30, 20,-10,-30,
            -30,-30,  0,  0,  0,  0,-30,-30,
            -50,-30,-30,-30,-30,-30,-30,-50
        )
    }
}
