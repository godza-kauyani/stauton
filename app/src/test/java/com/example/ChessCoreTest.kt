package com.example

import com.example.chess.BuiltInEngine
import com.example.chess.ChessPosition
import com.example.chess.EngineOptions
import com.example.chess.GameStatus
import com.example.chess.LichessPuzzleParser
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

    @Test
    fun lichessCsvRowParsesAndRoundTrips() {
        val row = "00sHx,q3k1nr/1pp1nQpp/3p4/1P2p3/4P3/B1PP1b2/B5PP/5K2 b k - 0 17," +
            "e8d7 a2e6 d7d8 f7f8,1760,80,83,72,mate mateIn2 middlegame short," +
            "https://lichess.org/yyznGmXs/black#34,Italian_Game Italian_Game_Classical_Variation"
        val puzzle = LichessPuzzleParser.parseCsvLine(row)
        assertNotNull("Expected valid Lichess puzzle row 00sHx", puzzle)
        puzzle!!
        assertEquals("00sHx", puzzle.id)
        assertEquals("e8d7", puzzle.setupMoveUci)
        assertEquals(listOf("a2e6", "d7d8", "f7f8"), puzzle.solutionUci)
        assertTrue("Expected mate-in-2 puzzle to end in checkmate", puzzle.endsInCheckmate)
        assertEquals(1760, puzzle.rating)
        assertEquals(72, puzzle.plays)
        assertEquals(83, puzzle.popularity)
        assertTrue(puzzle.opening?.contains("Italian Game") == true)
        assertTrue(LichessPuzzleParser.matchesTheme(puzzle, "mateIn2"))
        assertFalse(LichessPuzzleParser.matchesTheme(puzzle, "fork"))

        val cachedLine = LichessPuzzleParser.toCacheCsvLine(puzzle)
        assertNotNull(cachedLine)
        val reparsed = LichessPuzzleParser.parseCsvLine(cachedLine!!)
        assertNotNull(reparsed)
        reparsed!!
        assertEquals(puzzle.id, reparsed.id)
        assertEquals(puzzle.fen, reparsed.fen)
        assertEquals(puzzle.setupMoveUci, reparsed.setupMoveUci)
        assertEquals(puzzle.solutionUci, reparsed.solutionUci)
        assertEquals(puzzle.rating, reparsed.rating)
        assertEquals(puzzle.themes, reparsed.themes)
    }

    @Test
    fun lichessApiPayloadResolvesInitialPlyVariants() {
        val spacePgn = "e4 e5 Qh5 Nc6 Bc4 Nf6"
        // Standard 0-indexed initialPly = 5 (6th move Nf6 is the triggering blunder)
        val zeroIndexed = LichessPuzzleParser.fromApiPayload(
            id = "daily1",
            pgn = spacePgn,
            initialPly = 5,
            explicitFen = null,
            solutionUci = listOf("h5f7"),
            rating = 900,
            plays = 15000,
            themes = listOf("mateIn1", "opening"),
            isDaily = true
        )
        assertNotNull(zeroIndexed)
        assertEquals("g8f6", zeroIndexed!!.setupMoveUci)
        assertEquals("Daily Puzzle", zeroIndexed.title)
        assertTrue(zeroIndexed.endsInCheckmate)
        assertTrue(zeroIndexed.isDaily)

        // Full PGN with extra trailing move + 1-indexed initialPly = 6
        val oneIndexed = LichessPuzzleParser.fromApiPayload(
            id = "daily2",
            pgn = "e4 e5 Qh5 Nc6 Bc4 Nf6 Qxf7#",
            initialPly = 6,
            explicitFen = null,
            solutionUci = listOf("h5f7"),
            rating = 900
        )
        assertNotNull(oneIndexed)
        assertEquals("g8f6", oneIndexed!!.setupMoveUci)
        assertEquals(zeroIndexed.fen, oneIndexed.fen)

        // Truncated PGN with null initialPly
        val truncated = LichessPuzzleParser.fromApiPayload(
            id = "daily3",
            pgn = spacePgn,
            initialPly = null,
            explicitFen = null,
            solutionUci = listOf("h5f7"),
            rating = 900
        )
        assertNotNull(truncated)
        assertEquals(zeroIndexed.fen, truncated!!.fen)
    }

    @Test
    fun lichessFastParserAndHelpersWork() {
        val header = "PuzzleId,FEN,Moves,Rating,RatingDeviation,Popularity,NbPlays,Themes,GameUrl,OpeningTags"
        assertEquals(null, LichessPuzzleParser.parseCsvLineFast(header))

        val row = "00sHx,q3k1nr/1pp1nQpp/3p4/1P2p3/4P3/B1PP1b2/B5PP/5K2 b k - 0 17," +
            "e8d7 a2e6 d7d8 f7f8,1760,80,83,72,mate   mateIn2\tmiddlegame,https://lichess.org/yyznGmXs/black#34,Italian_Game"
        val parsed = LichessPuzzleParser.parseCsvLineFast(row)
        assertNotNull(parsed)
        parsed!!
        assertEquals("00sHx", parsed.id)
        assertEquals(1760, parsed.rating)
        assertEquals(83, parsed.popularity)
        assertEquals(72, parsed.plays)
        assertEquals(" mate mateIn2 middlegame ", parsed.themesPadded)
        assertTrue(parsed.bucket in 0..99)
        assertEquals(parsed.bucket, LichessPuzzleParser.computeBucket("00sHx"))

        // Quoted CSV row with comma inside opening field
        val quoted = "00sHx,q3k1nr/1pp1nQpp/3p4/1P2p3/4P3/B1PP1b2/B5PP/5K2 b k - 0 17," +
            "e8d7 a2e6,1500,75,50,10,fork short,https://lichess.org/abc,\"Sicilian, Najdorf\""
        val qParsed = LichessPuzzleParser.parseCsvLineFast(quoted)
        assertNotNull(qParsed)
        assertEquals("Sicilian, Najdorf", qParsed!!.openingTags)

        assertEquals("00sHx", LichessPuzzleParser.extractPuzzleId("https://lichess.org/training/00sHx?ref=share"))
        assertEquals("00sHx", LichessPuzzleParser.extractPuzzleId("#00sHx"))
        assertEquals(null, LichessPuzzleParser.extractPuzzleId("bad id!"))
        assertEquals("14.5 MB", LichessPuzzleParser.formatBytes(14_500_000L))
        assertEquals("10,000", LichessPuzzleParser.formatCount(10_000))
    }

    @Test
    fun oexResolverAndUciParsersWork() {
        val abis = listOf("arm64-v8a", "armeabi-v7a")

        // Exact & pipe-separated ABI matching prefers arm64-v8a (rank 0) over armeabi-v7a (rank 1)
        assertEquals(0 to "arm64-v8a", com.kalab.chess.enginesupport.ChessEngineResolver.matchAbi("armeabi-v7a|arm64-v8a", abis))
        assertEquals(0 to "arm64-v8a", com.kalab.chess.enginesupport.ChessEngineResolver.matchAbi("aarch64", abis))
        assertEquals(1 to "armeabi-v7a", com.kalab.chess.enginesupport.ChessEngineResolver.matchAbi("armeabi-v7a-neon", abis))
        assertEquals(null, com.kalab.chess.enginesupport.ChessEngineResolver.matchAbi("x86_64|x86", abis))
        assertEquals(2 to "arm64-v8a", com.kalab.chess.enginesupport.ChessEngineResolver.matchAbi(null, abis))

        // Duplicate engine names collapse to best ABI; distinct names are preserved
        val raw = listOf(
            com.kalab.chess.enginesupport.ChessEngineResolver.RawEngineEntry("Stockfish 17", "sf_v7", "armeabi-v7a", "auth", null),
            com.kalab.chess.enginesupport.ChessEngineResolver.RawEngineEntry("Stockfish 17", "libstockfish17.so", "arm64-v8a", "auth", null),
            com.kalab.chess.enginesupport.ChessEngineResolver.RawEngineEntry("Stockfish 17", "sf_x86", "x86", "auth", null),
            com.kalab.chess.enginesupport.ChessEngineResolver.RawEngineEntry("Texel 1.11", "libtexel.so", "arm64-v8a", "auth", null)
        )
        val selected = com.kalab.chess.enginesupport.ChessEngineResolver.selectBestEngines(raw, abis) { f ->
            if (f.endsWith(".so")) "/data/app/lib/$f" else null
        }
        assertEquals(2, selected.size)
        val sf = selected.first { it.name == "Stockfish 17" }
        assertEquals("libstockfish17.so", sf.fileName)
        assertEquals("arm64-v8a", sf.matchedAbi)
        assertEquals("/data/app/lib/libstockfish17.so", sf.nativePath)

        // Safe filename sanitization strips traversal segments
        val engine = com.kalab.chess.enginesupport.ChessEngine("SF", "../../arm64-v8a/libstockfish.so", "auth", "pkg", 17)
        assertEquals("libstockfish.so", engine.safeBaseFileName())

        // UCI option parsing
        val skill = com.example.chess.EngineCoordinator.parseUciOptionLine("option name Skill Level type spin default 20 min 0 max 20")
        assertNotNull(skill)
        assertEquals("Skill Level", skill!!.name)
        assertEquals("spin", skill.type)
        assertEquals(0, skill.min)
        assertEquals(20, skill.max)

        val elo = com.example.chess.EngineCoordinator.parseUciOptionLine("option name UCI_Elo type spin default 1320 min 1320 max 3190")
        assertEquals(1320, elo!!.min)
        assertEquals(3190, elo.max)

        // UCI info parsing normalizes score to White's perspective and ignores multipv >= 2
        val blackInfo = com.example.chess.EngineCoordinator.parseInfoLine(
            "info depth 18 multipv 1 score cp 45 nodes 120000 nps 950000 pv e7e5 g1f3",
            whiteToMove = false,
            engineName = "Stockfish"
        )
        assertNotNull(blackInfo)
        assertEquals(-45, blackInfo!!.scoreCp)
        assertEquals("e7e5", blackInfo.bestMoveUci)

        val secondaryPv = com.example.chess.EngineCoordinator.parseInfoLine(
            "info depth 18 multipv 2 score cp 12 pv c7c5",
            whiteToMove = false,
            engineName = "Stockfish"
        )
        assertEquals(null, secondaryPv)
    }
}
