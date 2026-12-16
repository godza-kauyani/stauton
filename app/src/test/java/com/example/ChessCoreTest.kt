package com.example

import com.example.chess.BuiltInEngine
import com.example.chess.ChessPosition
import com.example.chess.EngineOptions
import com.example.chess.GameStatus
import com.example.chess.OpeningBook
import com.example.chess.PgnCodec
import com.example.chess.PuzzleLibrary
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessCoreTest {

    @Test
    fun initialPositionHas20LegalMoves() {
        val pos = ChessPosition.initial()
        assertEquals(20, pos.generateLegalMoves().size)
        assertEquals(ChessPosition.START_FEN, pos.toFen())
    }

    @Test
    fun scholarsMateIsDetectedCorrectly() {
        val pgn = "1. e4 e5 2. Qh5 Nc6 3. Bc4 Nf6 4. Qxf7# 1-0"
        val parsed = PgnCodec.parse(pgn).getOrThrow()
        assertEquals(7, parsed.moves.size)
        val finalPos = ChessPosition.fromFen(parsed.moves.last().fenAfter)!!
        assertEquals(GameStatus.CHECKMATE, finalPos.status())
        assertEquals("1-0", parsed.result)
    }

    @Test
    fun enPassantAndCastlingAreLegal() {
        val epPos = ChessPosition.fromFen("rnbqkbnr/ppp1pppp/8/3pP3/8/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 3")!!
        val epMove = epPos.parseUciMove("e5d6")
        assertNotNull("En passant e5xd6 should be legal", epMove)
        assertTrue(epMove!!.enPassant)
        val afterEp = epPos.makeMove(epMove)
        assertEquals(null, afterEp.pieceAt(com.example.chess.Squares.fromAlgebraic("d5")!!))

        val castlePos = ChessPosition.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")!!
        assertNotNull(castlePos.parseSanMove("O-O"))
        assertNotNull(castlePos.parseSanMove("O-O-O"))
    }

    @Test
    fun allOpeningBookLinesAreStrictlyLegal() {
        for (line in OpeningBook.lines) {
            var pos = ChessPosition.initial()
            for ((idx, san) in line.movesSan.withIndex()) {
                val move = pos.parseSanMove(san)
                assertNotNull("Illegal move '$san' at index $idx in opening ${line.id}", move)
                pos = pos.makeMove(move!!)
            }
        }
        val detected = OpeningBook.detectOpening(listOf("e4", "c5", "Nf3", "d6", "d4", "cxd4", "Nxd4", "Nf6", "Nc3", "a6"))
        assertEquals("B90", detected?.eco)
    }

    @Test
    fun allPuzzlesHaveValidFensAndLegalSolutions() {
        val errors = mutableListOf<String>()
        for (puzzle in PuzzleLibrary.puzzles) {
            var pos = ChessPosition.fromFen(puzzle.fen)
            if (pos == null) {
                errors.add("Invalid FEN in ${puzzle.id}: ${puzzle.fen}")
                continue
            }
            if (puzzle.solutionUci.isEmpty()) {
                errors.add("Solution empty in ${puzzle.id}")
                continue
            }
            var ok = true
            for ((idx, uci) in puzzle.solutionUci.withIndex()) {
                val move = pos!!.parseUciMove(uci)
                if (move == null) {
                    errors.add("Illegal move '$uci' at step $idx in ${puzzle.id}")
                    ok = false
                    break
                }
                pos = pos.makeMove(move)
            }
            if (ok && puzzle.endsInCheckmate && pos!!.status() != GameStatus.CHECKMATE) {
                errors.add("Expected checkmate at end of ${puzzle.id} (${puzzle.title}), got ${pos.status()}")
            }
        }
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }

    @Test
    fun pgnRoundTripPreservesMoves() {
        val original = """
            [Event "Test"]
            [White "Alice"]
            [Black "Bob"]
            [Result "1/2-1/2"]

            1. d4 d5 2. c4 e6 3. Nc3 Nf6 {Queen's Gambit Declined} 4. Nf3 Be7 1/2-1/2
        """.trimIndent()
        val parsed = PgnCodec.parse(original).getOrThrow()
        assertEquals(8, parsed.moves.size)
        val exported = PgnCodec.export(parsed.tags, parsed.moves, parsed.result)
        val reparsed = PgnCodec.parse(exported).getOrThrow()
        assertEquals(parsed.moves.map { it.san }, reparsed.moves.map { it.san })
    }

    @Test
    fun builtInEngineFindsMateInOne() = runBlocking {
        val engine = BuiltInEngine()
        val pos = ChessPosition.fromFen("6k1/5ppp/8/8/8/2r5/5PPP/3R2K1 w - - 0 1")!!
        val eval = engine.search(pos, EngineOptions(skillLevel = 20, searchDepth = 2, moveTimeMs = 1000))
        assertEquals("d1d8", eval.bestMoveUci)
    }
}
