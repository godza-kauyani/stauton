package com.example.chess

data class ChessPuzzle(
    val id: String,
    val title: String,
    val fen: String,
    /**
     * Sequence of UCI moves starting with the player's first winning move.
     * Even indices (0, 2, ...) are player moves; odd indices (1, 3, ...) are opponent replies.
     */
    val solutionUci: List<String>,
    val rating: Int,
    val theme: String,
    val hint: String,
    val explanation: String,
    val endsInCheckmate: Boolean = false,
    val setupMoveUci: String? = null,
    val preSetupFen: String? = null,
    val themes: List<String> = listOf(theme),
    val plays: Int = 0,
    val popularity: Int? = null,
    val opening: String? = null,
    val gameUrl: String? = null,
    val playersSummary: String? = null,
    val isDaily: Boolean = false,
    val source: String = "Lichess"
)

object PuzzleLibrary {
    val themes: List<String> = listOf(
        "All",
        "Mate in 1",
        "Mate in 2",
        "Back Rank",
        "Fork",
        "Pin & Skewer",
        "Sacrifice",
        "Endgame"
    )

    val puzzles: List<ChessPuzzle> = listOf(
        ChessPuzzle(
            id = "pz_001",
            title = "Unprotected Back Rank",
            fen = "6k1/5ppp/8/8/8/2r5/5PPP/3R2K1 w - - 0 1",
            solutionUci = listOf("d1d8"),
            rating = 800,
            theme = "Back Rank",
            hint = "Look all the way up the open d-file.",
            explanation = "Rd8# traps the black king behind its own unmoved kingside pawns.",
            endsInCheckmate = true
        ),
        ChessPuzzle(
            id = "pz_002",
            title = "Ladder Checkmate",
            fen = "3k4/R7/8/8/8/8/1R6/6K1 w - - 0 1",
            solutionUci = listOf("b2b8"),
            rating = 820,
            theme = "Endgame",
            hint = "Your a7 rook already cuts off the 7th rank.",
            explanation = "Rb8# completes the classic two-rook lawnmower mate on the edge of the board.",
            endsInCheckmate = true
        ),
        ChessPuzzle(
            id = "pz_003",
            title = "Scholar's Battery",
            fen = "r1bqk2r/pppp1ppp/2n2n2/2b1p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4",
            solutionUci = listOf("h5f7"),
            rating = 850,
            theme = "Mate in 1",
            hint = "Attack the weakest square next to Black's king.",
            explanation = "Qxf7# is defended by the c4 bishop, leaving the black king no escape.",
            endsInCheckmate = true
        ),
        ChessPuzzle(
            id = "pz_004",
            title = "Long Diagonal Battery",
            fen = "6k1/5p1p/6p1/8/8/2Q5/1B4PP/6K1 w - - 0 1",
            solutionUci = listOf("c3g7"),
            rating = 880,
            theme = "Mate in 1",
            hint = "Slide your queen straight into the king's shelter, backed by your bishop.",
            explanation = "Qg7# uses the b2 bishop to shield the queen on the weakened dark squares.",
            endsInCheckmate = true
        ),
        ChessPuzzle(
            id = "pz_005",
            title = "Fool's Diagonal",
            fen = "rnbqkbnr/pppp1ppp/8/4p3/6P1/5P2/PPPPP2P/RNBQKBNR b KQkq - 0 2",
            solutionUci = listOf("d8h4"),
            rating = 900,
            theme = "Mate in 1",
            hint = "Exploit the fatally opened e1-h4 diagonal.",
            explanation = "Qh4# punishes the weakened kingside pawns with immediate checkmate.",
            endsInCheckmate = true
        ),
        ChessPuzzle(
            id = "pz_006",
            title = "Corridor Finish",
            fen = "3r2k1/5ppp/8/8/8/8/5PPP/6K1 b - - 0 1",
            solutionUci = listOf("d8d1"),
            rating = 920,
            theme = "Back Rank",
            hint = "White forgot to make an escape square (luft) for the king.",
            explanation = "Rd1# delivers an instant back-rank checkmate against the boxed-in king.",
            endsInCheckmate = true
        ),
        ChessPuzzle(
            id = "pz_007",
            title = "Arabian Mate",
            fen = "7k/8/5N1K/8/8/8/8/6R1 w - - 0 1",
            solutionUci = listOf("g1g8"),
            rating = 950,
            theme = "Mate in 1",
            hint = "Your knight protects g8 and steals the h7 flight square.",
            explanation = "Rg8# combines rook and knight in the timeless Arabian checkmate.",
            endsInCheckmate = true
        ),
        ChessPuzzle(
            id = "pz_008",
            title = "Crowning Glory",
            fen = "7k/5P1P/6K1/8/8/8/8/8 w - - 0 1",
            solutionUci = listOf("f7f8q"),
            rating = 960,
            theme = "Endgame",
            hint = "Promote the pawn straight to a queen.",
            explanation = "f8=Q# (or f8=R#) mates instantly with the h7 pawn guarding the corner.",
            endsInCheckmate = true
        ),
        ChessPuzzle(
            id = "pz_009",
            title = "Smothered Corner",
            fen = "6rk/6pp/7N/8/8/8/5PPP/6K1 w - - 0 1",
            solutionUci = listOf("h6f7"),
            rating = 1000,
            theme = "Mate in 1",
            hint = "Black's own rook and pawns completely surround the king.",
            explanation = "Nf7# leaps over the defense for a textbook smothered checkmate.",
            endsInCheckmate = true
        ),
        ChessPuzzle(
            id = "pz_010",
            title = "Epaulette Mate",
            fen = "3rkr2/8/8/5P2/8/1Q6/5PPP/6K1 w - - 0 1",
            solutionUci = listOf("b3e6"),
            rating = 1030,
            theme = "Mate in 1",
            hint = "Black's rooks stand like shoulder pads blocking both side squares.",
            explanation = "Qe6# is supported by the f5 pawn while the king's own rooks seal its fate.",
            endsInCheckmate = true
        ),
        ChessPuzzle(
            id = "pz_011",
            title = "Family Fork on c7",
            fen = "r1b1k2r/ppp2ppp/2n1q3/1N6/8/8/PPP2PPP/R2Q1RK1 w kq - 0 1",
            solutionUci = listOf("b5c7", "e8e7", "c7e6"),
            rating = 1060,
            theme = "Fork",
            hint = "Your knight can attack the king, queen, and rook at once.",
            explanation = "Nxc7+ forks the king, queen, and rook—winning Black's queen cleanly."
        ),
        ChessPuzzle(
            id = "pz_012",
            title = "Absolute Bishop Pin",
            fen = "5k2/5pp1/3q3p/8/8/P5P1/5P1P/4B1K1 w - - 0 1",
            solutionUci = listOf("e1b4", "f8e7", "b4d6"),
            rating = 1090,
            theme = "Pin & Skewer",
            hint = "Your a3 pawn can safely anchor a bishop on b4.",
            explanation = "Bb4 pins the black queen directly to the king, winning it on the next move."
        ),
        ChessPuzzle(
            id = "pz_013",
            title = "Royal Knight Leap",
            fen = "8/2q3kp/6p1/8/5N2/8/5PPP/6K1 w - - 0 1",
            solutionUci = listOf("f4e6", "g7f6", "e6c7"),
            rating = 1110,
            theme = "Fork",
            hint = "Jump your knight to a central square checking the king and eyeing c7.",
            explanation = "Ne6+ hits both king and queen simultaneously with no pawn left on f7 to capture."
        ),
        ChessPuzzle(
            id = "pz_014",
            title = "Central Rook Skewer",
            fen = "4q3/8/8/4k3/8/8/5PPP/R5K1 w - - 0 1",
            solutionUci = listOf("a1e1", "e5d6", "e1e8"),
            rating = 1130,
            theme = "Pin & Skewer",
            hint = "Check the king so it must step aside and expose the queen behind it.",
            explanation = "Re1+ skewers the king to the e8 queen, claiming a decisive material advantage."
        ),
        ChessPuzzle(
            id = "pz_015",
            title = "Bishop-Backed Raid",
            fen = "6k1/5ppp/8/8/2B5/8/5QPP/6K1 w - - 0 1",
            solutionUci = listOf("f2f7", "g8h8", "f7f8"),
            rating = 1150,
            theme = "Mate in 2",
            hint = "Capture on f7 with check to shove the king into the corner.",
            explanation = "Qxf7+ forces Kh8, after which Qf8# (or Qg8#) finishes the game.",
            endsInCheckmate = true
        ),
        ChessPuzzle(
            id = "pz_016",
            title = "Diagonal Double Attack",
            fen = "6k1/5ppp/8/8/2q5/8/5PPP/R3K3 b Q - 0 1",
            solutionUci = listOf("c4c3", "e1e2", "c3a1"),
            rating = 1180,
            theme = "Fork",
            hint = "Step the queen to the long dark diagonal with check.",
            explanation = "Qc3+ checks the king while picking off the undefended rook on a1."
        ),
        ChessPuzzle(
            id = "pz_017",
            title = "Damiano's Pawn Wedge",
            fen = "6k1/5p1p/6P1/8/8/8/5Q2/6K1 w - - 0 1",
            solutionUci = listOf("f2f7", "g8h8", "f7h7"),
            rating = 1200,
            theme = "Mate in 2",
            hint = "Check on f7 using your advanced g6 pawn as an anchor.",
            explanation = "Qxf7+ Kh8 Qxh7# uses the g6 pawn to guard the mating queen on h7.",
            endsInCheckmate = true
        ),
        ChessPuzzle(
            id = "pz_018",
            title = "Queen Deflection Sacrifice",
            fen = "2r1r1k1/5ppp/8/8/8/6P1/4QP1P/4R1K1 w - - 0 1",
            solutionUci = listOf("e2e8", "c8e8", "e1e8"),
            rating = 1250,
            theme = "Sacrifice",
            hint = "Clear the e-file boldly with your queen.",
            explanation = "Qxe8+ forces Rxe8, clearing the way for Rxe8# on the back rank.",
            endsInCheckmate = true
        ),
        ChessPuzzle(
            id = "pz_019",
            title = "Counter-Corridor Sacrifice",
            fen = "4r1k1/4qp1p/6p1/8/8/8/5PPP/2R1R1K1 b - - 0 1",
            solutionUci = listOf("e7e1", "c1e1", "e8e1"),
            rating = 1280,
            theme = "Back Rank",
            hint = "Trade your queen for a rook to overload White's first rank.",
            explanation = "Qxe1+ forces Rxe1 and then Rxe1# lands the decisive back-rank mate.",
            endsInCheckmate = true
        ),
        ChessPuzzle(
            id = "pz_020",
            title = "Morphy's Opera Finale",
            fen = "4kb1r/p2n1ppp/4q3/4p1B1/4P3/1Q6/PPP2PPP/2KR4 w k - 1 16",
            solutionUci = listOf("b3b8", "d7b8", "d1d8"),
            rating = 1310,
            theme = "Sacrifice",
            hint = "Deflect the d7 knight from guarding d8 (Paris, 1858).",
            explanation = "Qb8+! Nxb8 Rd8# is Paul Morphy's immortal Opera Game checkmate.",
            endsInCheckmate = true
        ),
        ChessPuzzle(
            id = "pz_021",
            title = "Discovered Check Discovery",
            fen = "r3k2r/pppq1ppp/8/8/4B3/8/PPP2PPP/R3R1K1 w kq - 0 1",
            solutionUci = listOf("e4c6", "e8f8", "c6d7"),
            rating = 1330,
            theme = "Pin & Skewer",
            hint = "Move the e4 bishop off the e-file with a vicious discovered check.",
            explanation = "Bc6+ unleashes a check from the e1 rook while winning Black's pinned queen."
        ),
        ChessPuzzle(
            id = "pz_022",
            title = "Philidor's Smothered Finish",
            fen = "r4r1k/6pp/7N/8/2Q5/8/5PPP/6K1 w - - 0 1",
            solutionUci = listOf("c4g8", "f8g8", "h6f7"),
            rating = 1360,
            theme = "Sacrifice",
            hint = "Force Black's own rook onto g8 to seal the king in.",
            explanation = "Qg8+! Rxg8 Nf7# forces the rook to entomb its own king for smothered mate.",
            endsInCheckmate = true
        ),
        ChessPuzzle(
            id = "pz_023",
            title = "Black's Diagonal Squeeze",
            fen = "6k1/5ppp/5q2/2b5/8/8/5PPP/6K1 b - - 0 1",
            solutionUci = listOf("f6f2", "g1h1", "f2f1"),
            rating = 1380,
            theme = "Mate in 2",
            hint = "Crash through on f2 with the c5 bishop guarding you.",
            explanation = "Qxf2+ forces Kh1, leaving Qf1# (or Qg1#) completely unstoppable.",
            endsInCheckmate = true
        ),
        ChessPuzzle(
            id = "pz_024",
            title = "Lolli's Quiet Killer",
            fen = "5rk1/5p1p/5Pp1/8/7Q/7P/5PP1/6K1 w - - 0 1",
            solutionUci = listOf("h4h6", "g8h8", "h6g7"),
            rating = 1420,
            theme = "Mate in 2",
            hint = "Not every mate starts with a check — infiltrate the dark squares.",
            explanation = "Qh6! quietly threatens Qg7#, which Black has zero way to stop.",
            endsInCheckmate = true
        )
    )
}
