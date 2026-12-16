package com.example.chess

data class OpeningLine(
    val id: String,
    val eco: String,
    val name: String,
    val family: String, // "1. e4", "1. d4", "Sicilian", "Flank", "Gambits"
    val side: PieceColor,
    val movesSan: List<String>,
    val description: String,
    val keyIdeas: List<String>,
    val whiteWinPct: Int,
    val drawPct: Int,
    val blackWinPct: Int
)

data class BookCandidate(
    val san: String,
    val uci: String,
    val lineCount: Int,
    val whiteWinPct: Int,
    val drawPct: Int,
    val blackWinPct: Int,
    val sampleOpening: String
)

object OpeningBook {
    val lines: List<OpeningLine> = listOf(
        // --- 1. e4 Open Games ---
        OpeningLine(
            id = "c50_italian_giuoco",
            eco = "C53",
            name = "Italian Game: Giuoco Piano",
            family = "1. e4",
            side = PieceColor.WHITE,
            movesSan = listOf("e4", "e5", "Nf3", "Nc6", "Bc4", "Bc5", "c3", "Nf6", "d3", "d6", "O-O"),
            description = "The 'Quiet Game' fights harmoniously for the center with c3 and d3/d4 while keeping f7 under steady pressure.",
            keyIdeas = listOf("Prepare d4 or maneuver Nbd2-f1-g3", "Castle early and contest the center", "Watch tactical motifs against f7"),
            whiteWinPct = 36, drawPct = 38, blackWinPct = 26
        ),
        OpeningLine(
            id = "c51_evans_gambit",
            eco = "C51",
            name = "Italian Game: Evans Gambit",
            family = "Gambits",
            side = PieceColor.WHITE,
            movesSan = listOf("e4", "e5", "Nf3", "Nc6", "Bc4", "Bc5", "b4", "Bxb4", "c3", "Ba5", "d4", "exd4", "O-O"),
            description = "A romantic sacrifice of the b-pawn to deflect Black's bishop and seize a blazing lead in development and central control.",
            keyIdeas = listOf("Blast open the center before Black castles", "Target f7 with Qb3 and Ba3", "Trade time and lines for a single pawn"),
            whiteWinPct = 44, drawPct = 24, blackWinPct = 32
        ),
        OpeningLine(
            id = "c57_two_knights",
            eco = "C57",
            name = "Two Knights Defense: Knight Attack",
            family = "1. e4",
            side = PieceColor.WHITE,
            movesSan = listOf("e4", "e5", "Nf3", "Nc6", "Bc4", "Nf6", "Ng5", "d5", "exd5", "Na5", "Bb5+", "c6", "dxc6", "bxc6", "Be2"),
            description = "A razor-sharp battle where White immediately raids f7 and Black counter-sacrifices a pawn for rapid piece activity.",
            keyIdeas = listOf("Keep the extra pawn while untangling safely", "Punish the premature Nxd5? (Fried Liver)", "Retreat the bishop to e2 or d3"),
            whiteWinPct = 41, drawPct = 28, blackWinPct = 31
        ),
        OpeningLine(
            id = "c65_ruy_lopez_berlin",
            eco = "C65",
            name = "Ruy Lopez: Berlin Defense",
            family = "1. e4",
            side = PieceColor.BLACK,
            movesSan = listOf("e4", "e5", "Nf3", "Nc6", "Bb5", "Nf6", "O-O", "Nxe4", "d4", "Nd6", "Bxc6", "dxc6", "dxe5", "Nf5"),
            description = "Made famous at the world championship level, Black concedes doubled pawns to neutralize White's attack with the bishop pair.",
            keyIdeas = listOf("Activate both bishops in the endgame", "Neutralize White's kingside pawn majority", "Keep the king centralized after queen trades"),
            whiteWinPct = 29, drawPct = 51, blackWinPct = 20
        ),
        OpeningLine(
            id = "c78_ruy_lopez_morphy",
            eco = "C88",
            name = "Ruy Lopez: Closed Morphy Defense",
            family = "1. e4",
            side = PieceColor.WHITE,
            movesSan = listOf("e4", "e5", "Nf3", "Nc6", "Bb5", "a6", "Ba4", "Nf6", "O-O", "Be7", "Re1", "b5", "Bb3", "O-O"),
            description = "The pinnacle of classical chess strategy, weaving long-term positional pressure against Black's center and kingside.",
            keyIdeas = listOf("Classic Nbd2-f1-g3 knight tour", "Build a massive center with c3 and d4", "Preserve the light-squared 'Spanish' bishop"),
            whiteWinPct = 37, drawPct = 41, blackWinPct = 22
        ),
        OpeningLine(
            id = "c45_scotch_game",
            eco = "C45",
            name = "Scotch Game: Classical",
            family = "1. e4",
            side = PieceColor.WHITE,
            movesSan = listOf("e4", "e5", "Nf3", "Nc6", "d4", "exd4", "Nxd4", "Bc5", "Be3", "Qf6", "c3", "Nge7"),
            description = "White opens the center on move three, sidestepping heavy Ruy Lopez theory in favor of open lines and quick space.",
            keyIdeas = listOf("Secure the central knight on d4 or trade", "Exploit the open d-file and space on e4", "Develop Bc4 and castle kingside smoothly"),
            whiteWinPct = 38, drawPct = 35, blackWinPct = 27
        ),
        OpeningLine(
            id = "c42_petrov_defense",
            eco = "C42",
            name = "Petrov's Defense: Classical",
            family = "1. e4",
            side = PieceColor.BLACK,
            movesSan = listOf("e4", "e5", "Nf3", "Nf6", "Nxe5", "d6", "Nf3", "Nxe4", "d4", "d5", "Bd3", "Nc6", "O-O", "Be7"),
            description = "Rock-solid counterattack against e4; Black immediately mirrors White and builds an outpost on e4.",
            keyIdeas = listOf("Kick the e5 knight with d6 first", "Anchor the e4 square with d5", "Develop smoothly and liquidate pressure"),
            whiteWinPct = 32, drawPct = 47, blackWinPct = 21
        ),
        OpeningLine(
            id = "c29_vienna_gambit",
            eco = "C29",
            name = "Vienna Game: Vienna Gambit",
            family = "Gambits",
            side = PieceColor.WHITE,
            movesSan = listOf("e4", "e5", "Nc3", "Nf6", "f4", "d5", "fxe5", "Nxe4", "Nf3", "Bc5", "d4", "Bb4"),
            description = "A fierce hybrid of the King's Gambit and classical development, opening the f-file for an immediate kingside initiative.",
            keyIdeas = listOf("Punish exf4? with e5 displacing the knight", "Control the half-open f-file after O-O", "Keep the e5/d4 pawn wedge active"),
            whiteWinPct = 43, drawPct = 25, blackWinPct = 32
        ),
        OpeningLine(
            id = "c33_kings_gambit",
            eco = "C36",
            name = "King's Gambit Accepted",
            family = "Gambits",
            side = PieceColor.WHITE,
            movesSan = listOf("e4", "e5", "f4", "exf4", "Nf3", "d5", "exd5", "Nf6", "Bc4", "Nxd5", "O-O", "Be7"),
            description = "One of chess's oldest gambits: sacrifice the f-pawn to shatter Black's center and launch an all-out assault along the f-file.",
            keyIdeas = listOf("Stop Qh4+ with Nf3", "Build a rapid d4/e4 center", "Attack f4 and f7 with castle-connected rooks"),
            whiteWinPct = 40, drawPct = 22, blackWinPct = 38
        ),
        OpeningLine(
            id = "c47_four_knights",
            eco = "C48",
            name = "Four Knights: Spanish Variation",
            family = "1. e4",
            side = PieceColor.WHITE,
            movesSan = listOf("e4", "e5", "Nf3", "Nc6", "Nc3", "Nf6", "Bb5", "Bb4", "O-O", "O-O", "d3", "d6"),
            description = "Pure classical harmony — both sides develop every knight and castle before breaking symmetry with d4 or Nd5.",
            keyIdeas = listOf("Pin with Bg5 and leap to d5", "Avoid premature simplification", "Keep the pawn structure healthy"),
            whiteWinPct = 34, drawPct = 43, blackWinPct = 23
        ),
        OpeningLine(
            id = "c41_philidor_defense",
            eco = "C41",
            name = "Philidor Defense: Hanham",
            family = "1. e4",
            side = PieceColor.BLACK,
            movesSan = listOf("e4", "e5", "Nf3", "d6", "d4", "exd4", "Nxd4", "Nf6", "Nc3", "Be7", "Be2", "O-O"),
            description = "A resilient, compact fortress guarding e5 with pawns and preparing counterplay with Re8 and c6/d5.",
            keyIdeas = listOf("Absorb pressure without creating weaknesses", "Strike the center with c6-d5 or f5", "Coordinate pieces behind the pawn chain"),
            whiteWinPct = 42, drawPct = 32, blackWinPct = 26
        ),

        // --- Sicilian Defense ---
        OpeningLine(
            id = "b90_sicilian_najdorf",
            eco = "B90",
            name = "Sicilian Defense: Najdorf",
            family = "Sicilian",
            side = PieceColor.BLACK,
            movesSan = listOf("e4", "c5", "Nf3", "d6", "d4", "cxd4", "Nxd4", "Nf6", "Nc3", "a6", "Be3", "e5", "Nb3", "Be6"),
            description = "The Rolls-Royce of chess openings. The subtle 5...a6 denies b5 to every White piece and sparks dynamic mutual attacks.",
            keyIdeas = listOf("Control b5 and prepare b5 or e5", "Launch queenside play along the c-file", "Fight actively against White's kingside storm"),
            whiteWinPct = 35, drawPct = 34, blackWinPct = 31
        ),
        OpeningLine(
            id = "b76_sicilian_dragon",
            eco = "B76",
            name = "Sicilian Defense: Dragon (Yugoslav)",
            family = "Sicilian",
            side = PieceColor.BLACK,
            movesSan = listOf("e4", "c5", "Nf3", "d6", "d4", "cxd4", "Nxd4", "Nf6", "Nc3", "g6", "Be3", "Bg7", "f3", "O-O", "Qd2", "Nc6"),
            description = "Opposite-side castling fireworks! Black's monster fianchettoed g7 bishop breathes fire straight at White's queenside.",
            keyIdeas = listOf("Fire the g7 bishop down the long diagonal", "Consider thematic Rxc3 exchange sacrifices", "Race against White's h4-h5 punch"),
            whiteWinPct = 41, drawPct = 27, blackWinPct = 32
        ),
        OpeningLine(
            id = "b33_sicilian_sveshnikov",
            eco = "B33",
            name = "Sicilian Defense: Sveshnikov",
            family = "Sicilian",
            side = PieceColor.BLACK,
            movesSan = listOf("e4", "c5", "Nf3", "Nc6", "d4", "cxd4", "Nxd4", "Nf6", "Nc3", "e5", "Ndb5", "d6", "Bg5", "a6", "Na3", "b5"),
            description = "Hyper-dynamic modern chess: Black accepts a hole on d5 in exchange for crushing activity, bishop pair, and f5 counterplay.",
            keyIdeas = listOf("Kick White's knight to the rim with a6-b5", "Break open the position with f7-f5", "Challenge the d5 outpost fiercely"),
            whiteWinPct = 34, drawPct = 39, blackWinPct = 27
        ),
        OpeningLine(
            id = "b23_sicilian_closed",
            eco = "B23",
            name = "Sicilian Defense: Closed",
            family = "Sicilian",
            side = PieceColor.WHITE,
            movesSan = listOf("e4", "c5", "Nc3", "Nc6", "g3", "g6", "Bg2", "Bg7", "d3", "d6", "f4", "e6", "Nf3", "Nge7"),
            description = "Sidesteps sharp Open Sicilian theory, building a patient kingside pawn avalanche backed by a fianchettoed bishop.",
            keyIdeas = listOf("Fianchetto on g2 and push f4-f5", "Slow down Black's b5 expansion", "Maneuver Be3, Qd2, and O-O"),
            whiteWinPct = 37, drawPct = 33, blackWinPct = 30
        ),
        OpeningLine(
            id = "b22_sicilian_alapin",
            eco = "B22",
            name = "Sicilian Defense: Alapin",
            family = "Sicilian",
            side = PieceColor.WHITE,
            movesSan = listOf("e4", "c5", "c3", "Nf6", "e5", "Nd5", "d4", "cxd4", "Nf3", "Nc6", "cxd4", "d6"),
            description = "Practical and principled: White prepares an immediate d4 pawn center while denying Black's asymmetrical Open Sicilian play.",
            keyIdeas = listOf("Recapture on d4 with a pawn", "Develop Bc4 and O-O with clean lead", "Pressure Black's displaced d5 knight"),
            whiteWinPct = 36, drawPct = 35, blackWinPct = 29
        ),

        // --- Semi-Open 1. e4 ---
        OpeningLine(
            id = "c11_french_classical",
            eco = "C02",
            name = "French Defense: Advance",
            family = "1. e4",
            side = PieceColor.BLACK,
            movesSan = listOf("e4", "e6", "d4", "d5", "e5", "c5", "c3", "Nc6", "Nf3", "Qb6", "a3", "c4"),
            description = "A classic clash of pawn chains: White claims kingside space while Black relentlessly undermines the d4 base.",
            keyIdeas = listOf("Pile pressure onto d4 with c5, Nc6, Qb6", "Use f6 later to shatter the e5 tip", "Solve the light-squared c8 bishop"),
            whiteWinPct = 38, drawPct = 31, blackWinPct = 31
        ),
        OpeningLine(
            id = "c18_french_winawer",
            eco = "C18",
            name = "French Defense: Winawer",
            family = "1. e4",
            side = PieceColor.BLACK,
            movesSan = listOf("e4", "e6", "d4", "d5", "Nc3", "Bb4", "e5", "c5", "a3", "Bxc3+", "bxc3", "Ne7", "Qg4", "O-O"),
            description = "Black trades off the dark-squared bishop to saddle White with doubled c-pawns and targets the queenside.",
            keyIdeas = listOf("Blockade the queenside with Qa5/Ba4", "Defend g7 against Qg4 raids", "Target White's fixed c-pawn weakness"),
            whiteWinPct = 39, drawPct = 32, blackWinPct = 29
        ),
        OpeningLine(
            id = "b12_caro_kann_advance",
            eco = "B12",
            name = "Caro-Kann Defense: Advance",
            family = "1. e4",
            side = PieceColor.BLACK,
            movesSan = listOf("e4", "c6", "d4", "d5", "e5", "Bf5", "Nf3", "e6", "Be2", "c5", "Be3", "cxd4", "Nxd4", "Ne7"),
            description = "Ultra-reliable structure: unlike the French, Black gets the light-squared bishop cleanly outside the pawn chain on move 3.",
            keyIdeas = listOf("Develop Bf5 before playing e6", "Undermine d4 with c5 in one crisp blow", "Enjoy a rock-solid endgame pawn structure"),
            whiteWinPct = 37, drawPct = 36, blackWinPct = 27
        ),
        OpeningLine(
            id = "b01_scandinavian",
            eco = "B01",
            name = "Scandinavian Defense: Qa5",
            family = "1. e4",
            side = PieceColor.BLACK,
            movesSan = listOf("e4", "d5", "exd5", "Qxd5", "Nc3", "Qa5", "d4", "Nf6", "Nf3", "c6", "Bc4", "Bf5"),
            description = "Immediately challenges White's e4 pawn on move one, creating an open d-file and clean Caro-Kann-like setup.",
            keyIdeas = listOf("Tuck the queen safely back to a5 or c7", "Play c6 and Bf5 before closing with e6", "Castle queenside for tactical punch"),
            whiteWinPct = 41, drawPct = 30, blackWinPct = 29
        ),
        OpeningLine(
            id = "b07_pirc_defense",
            eco = "B09",
            name = "Pirc Defense: Austrian Attack",
            family = "1. e4",
            side = PieceColor.BLACK,
            movesSan = listOf("e4", "d6", "d4", "Nf6", "Nc3", "g6", "f4", "Bg7", "Nf3", "O-O", "Bd3", "Na6"),
            description = "Hypermodern provocation: invite White to build a giant pawn center, then slice it apart with c5 or e5.",
            keyIdeas = listOf("Fianchetto Bg7 and castle swiftly", "Strike the center with c5 or e5", "Turn White's overextension into targets"),
            whiteWinPct = 43, drawPct = 27, blackWinPct = 30
        ),

        // --- 1. d4 Closed & Semi-Closed ---
        OpeningLine(
            id = "d37_qgd",
            eco = "D37",
            name = "Queen's Gambit Declined",
            family = "1. d4",
            side = PieceColor.BLACK,
            movesSan = listOf("d4", "d5", "c4", "e6", "Nc3", "Nf6", "Nf3", "Be7", "Bf4", "O-O", "e3", "c5"),
            description = "Timeless positional anchor. Black holds the central d5 stronghold and fights for classic equality via c5 or b6.",
            keyIdeas = listOf("Maintain a rock-solid pawn on d5", "Break with c5 once castled", "Prepare minority-attack defense"),
            whiteWinPct = 37, drawPct = 42, blackWinPct = 21
        ),
        OpeningLine(
            id = "d26_qga",
            eco = "D26",
            name = "Queen's Gambit Accepted",
            family = "1. d4",
            side = PieceColor.BLACK,
            movesSan = listOf("d4", "d5", "c4", "dxc4", "Nf3", "Nf6", "e3", "e6", "Bxc4", "c5", "O-O", "a6"),
            description = "Surrender the center temporarily in return for rapid, free piece development and a crisp c5 counterstrike.",
            keyIdeas = listOf("Do not greedily cling to the c4 pawn", "Strike the center with c5 immediately", "Expand on the queenside with a6 and b5"),
            whiteWinPct = 35, drawPct = 41, blackWinPct = 24
        ),
        OpeningLine(
            id = "d15_slav_defense",
            eco = "D17",
            name = "Slav Defense: Main Line",
            family = "1. d4",
            side = PieceColor.BLACK,
            movesSan = listOf("d4", "d5", "c4", "c6", "Nf3", "Nf6", "Nc3", "dxc4", "a4", "Bf5", "e3", "e6", "Bxc4", "Bb4"),
            description = "Combines the fortress solidity of d5 with complete freedom for the c8 bishop, keeping the dark squares ironclad.",
            keyIdeas = listOf("Support d5 with c6 so Bf5 stays free", "Capture dxc4 to seize active lines", "Contest e4 with Nbd7 and Bb4"),
            whiteWinPct = 35, drawPct = 41, blackWinPct = 24
        ),
        OpeningLine(
            id = "d02_london_system",
            eco = "D02",
            name = "London System",
            family = "1. d4",
            side = PieceColor.WHITE,
            movesSan = listOf("d4", "d5", "Bf4", "Nf6", "e3", "c5", "c3", "Nc6", "Nd2", "e6", "Ngf3", "Bd6", "Bg3"),
            description = "Modern tournament staple: an impenetrable c3-d4-e3 pyramid backing a steadfast dark-squared bishop and e5 outpost.",
            keyIdeas = listOf("Build the c3-d4-e3 stone pyramid", "Retreat Bg3 to open the h-file after Bxg3", "Plant a knight aggressively on e5"),
            whiteWinPct = 38, drawPct = 34, blackWinPct = 28
        ),
        OpeningLine(
            id = "e04_catalan_open",
            eco = "E04",
            name = "Catalan Opening: Open",
            family = "1. d4",
            side = PieceColor.WHITE,
            movesSan = listOf("d4", "Nf6", "c4", "e6", "g3", "d5", "Bg2", "dxc4", "Nf3", "Be7", "O-O", "O-O", "Qc2"),
            description = "A grandmaster favorite fusing the Queen's Gambit with a razor-sharp g2 bishop exerting crushing queenside pressure.",
            keyIdeas = listOf("Dominate the h1-a8 diagonal with Bg2", "Regain c4 with tempo via Qc2 or Na3", "Squeeze Black in long positional endgames"),
            whiteWinPct = 39, drawPct = 43, blackWinPct = 18
        ),
        OpeningLine(
            id = "e97_kings_indian",
            eco = "E97",
            name = "King's Indian Defense: Mar del Plata",
            family = "1. d4",
            side = PieceColor.BLACK,
            movesSan = listOf("d4", "Nf6", "c4", "g6", "Nc3", "Bg7", "e4", "d6", "Nf3", "O-O", "Be2", "e5", "O-O", "Nc6", "d5", "Ne7"),
            description = "Fischer and Kasparov's ferocious weapon! Black lets White roll queenside while launching a lethal f5-f4 kingside pawn storm.",
            keyIdeas = listOf("Reroute knight Ne7-e8/d7 and unleash f5", "Storm the kingside with g5-g4 and f4", "Sacrifice on h3 if White's king hides"),
            whiteWinPct = 40, drawPct = 29, blackWinPct = 31
        ),
        OpeningLine(
            id = "e32_nimzo_indian",
            eco = "E32",
            name = "Nimzo-Indian Defense",
            family = "1. d4",
            side = PieceColor.BLACK,
            movesSan = listOf("d4", "Nf6", "c4", "e6", "Nc3", "Bb4", "Qc2", "O-O", "a3", "Bxc3+", "Qxc3", "d5", "Nf3", "dxc4"),
            description = "Aron Nimzowitsch's masterpiece: pin the c3 knight to clamp down on e4 using pieces rather than pawns.",
            keyIdeas = listOf("Fight fiercely for the central e4 square", "Flexibly damage White's queenside pawns", "Transition seamlessly into b6/c5/d5 setups"),
            whiteWinPct = 34, drawPct = 42, blackWinPct = 24
        ),
        OpeningLine(
            id = "d85_grunfeld_exchange",
            eco = "D85",
            name = "Grünfeld Defense: Exchange",
            family = "1. d4",
            side = PieceColor.BLACK,
            movesSan = listOf("d4", "Nf6", "c4", "g6", "Nc3", "d5", "cxd5", "Nxd5", "e4", "Nxc3", "bxc3", "Bg7", "Nf3", "c5"),
            description = "Bold hypermodern counterattack: hand White a towering d4-e4 center and hammer it relentlessly with Bg7, c5, and Nc6.",
            keyIdeas = listOf("Target d4 with c5, Bg7, Nc6, Qa5", "Leverage the queenside passed pawn", "Keep the position maximally tactical"),
            whiteWinPct = 36, drawPct = 41, blackWinPct = 23
        ),
        OpeningLine(
            id = "a87_dutch_leningrad",
            eco = "A87",
            name = "Dutch Defense: Leningrad",
            family = "1. d4",
            side = PieceColor.BLACK,
            movesSan = listOf("d4", "f5", "g3", "Nf6", "Bg2", "g6", "Nf3", "Bg7", "O-O", "O-O", "c4", "d6"),
            description = "Ambitious and asymmetrical: fight for e4 on move one and blend a King's Indian fianchetto with an e5 break.",
            keyIdeas = listOf("Prepare the thematic e7-e5 break", "Keep the g7 bishop piercing the center", "Generate dynamic kingside chances"),
            whiteWinPct = 42, drawPct = 28, blackWinPct = 30
        ),

        // --- Flank Openings ---
        OpeningLine(
            id = "a20_english_opening",
            eco = "A21",
            name = "English Opening: Reversed Sicilian",
            family = "Flank",
            side = PieceColor.WHITE,
            movesSan = listOf("c4", "e5", "Nc3", "Nf6", "g3", "d5", "cxd5", "Nxd5", "Bg2", "Nb6", "Nf3", "Nc6", "O-O"),
            description = "Rich positional play from the flank — a Sicilian Defense played with an extra tempo, anchored by a dominant g2 bishop.",
            keyIdeas = listOf("Control the crucial d5 square", "Expand on the queenside with a3-b4", "Use the g2 bishop to rake the long diagonal"),
            whiteWinPct = 38, drawPct = 37, blackWinPct = 25
        ),
        OpeningLine(
            id = "a04_reti_opening",
            eco = "A09",
            name = "Réti Opening: Advance",
            family = "Flank",
            side = PieceColor.WHITE,
            movesSan = listOf("Nf3", "d5", "c4", "d4", "e3", "Nc6", "exd4", "Nxd4", "Nxd4", "Qxd4", "Nc3"),
            description = "Flexible hypermodern opening controlling the center from the wings before choosing the ideal pawn structure.",
            keyIdeas = listOf("Keep structure flexible for transpositions", "Attack d5 from the flank with c4", "Develop swiftly with g3, Bg2, and O-O"),
            whiteWinPct = 37, drawPct = 38, blackWinPct = 25
        ),
        OpeningLine(
            id = "a45_trompowsky",
            eco = "A45",
            name = "Trompowsky Attack",
            family = "Flank",
            side = PieceColor.WHITE,
            movesSan = listOf("d4", "Nf6", "Bg5", "Ne4", "Bf4", "d5", "e3", "c5", "Bd3", "Nf6", "c3"),
            description = "A sneaky, practical weapon that immediately questions Black's f6 knight and avoids conventional Indian defenses.",
            keyIdeas = listOf("Threaten Bxf6 to double Black's pawns", "Retreat cleanly to h4 or f4 after Ne4", "Build a rapid attacking setup with f3/e4"),
            whiteWinPct = 38, drawPct = 33, blackWinPct = 29
        ),
        OpeningLine(
            id = "a57_benko_gambit",
            eco = "A57",
            name = "Benko Gambit",
            family = "Gambits",
            side = PieceColor.BLACK,
            movesSan = listOf("d4", "Nf6", "c4", "c5", "d5", "b5", "cxb5", "a6", "bxa6", "Bxa6", "Nc3", "d6", "Nf3", "g6"),
            description = "Sacrifice a pawn for permanent, effortless positional pressure down the open a- and b-files and long diagonal.",
            keyIdeas = listOf("Double rooks on the half-open a/b files", "Keep pressure even into the endgame", "Target White's a2 and b2 pawns"),
            whiteWinPct = 38, drawPct = 30, blackWinPct = 32
        ),
        OpeningLine(
            id = "d00_blackmar_diemer",
            eco = "D00",
            name = "Blackmar-Diemer Gambit",
            family = "Gambits",
            side = PieceColor.WHITE,
            movesSan = listOf("d4", "d5", "e4", "dxe4", "Nc3", "Nf6", "f3", "exf3", "Nxf3", "Bg4", "h3", "Bxf3", "Qxf3"),
            description = "Aggressive gambit for 1. d4 players seeking blistering development, an open f-file, and immediate kingside fireworks.",
            keyIdeas = listOf("Open the f-file and castle rapidly", "Target b7 and f7 with tactical pressure", "Prioritize piece activity over material"),
            whiteWinPct = 40, drawPct = 21, blackWinPct = 39
        ),
        OpeningLine(
            id = "a02_birds_opening",
            eco = "A02",
            name = "Bird's Opening",
            family = "Flank",
            side = PieceColor.WHITE,
            movesSan = listOf("f4", "d5", "Nf3", "Nf6", "e3", "g6", "b3", "Bg7", "Bb2", "O-O", "Be2"),
            description = "A reversed Dutch Defense clamping down on e5 right away, steering opponents out of memorized main lines.",
            keyIdeas = listOf("Control the e5 outpost aggressively", "Pair a b2 fianchetto with an e3-f4 wedge", "Swing the rook or queen to the kingside"),
            whiteWinPct = 36, drawPct = 29, blackWinPct = 35
        )
    )

    val families: List<String> = listOf("All", "1. e4", "1. d4", "Sicilian", "Flank", "Gambits")

    private fun normalizeSan(san: String): String = san.trimEnd('+', '#', '!', '?')

    /**
     * Detects the deepest matching opening for a sequence of SAN moves played from the start position.
     */
    fun detectOpening(playedSan: List<String>): OpeningLine? {
        if (playedSan.isEmpty()) return null
        val normalizedPlayed = playedSan.map(::normalizeSan)
        var best: OpeningLine? = null
        var bestLen = 0
        for (line in lines) {
            val lineNorm = line.movesSan.map(::normalizeSan)
            var matched = 0
            val limit = minOf(normalizedPlayed.size, lineNorm.size)
            while (matched < limit && normalizedPlayed[matched] == lineNorm[matched]) {
                matched++
            }
            if (matched > bestLen && matched >= 2) {
                bestLen = matched
                best = line
            }
        }
        return best
    }

    fun isMoveInBook(playedBeforeSan: List<String>, moveSan: String): Boolean {
        val prefix = playedBeforeSan.map(::normalizeSan)
        val target = normalizeSan(moveSan)
        return lines.any { line ->
            line.movesSan.size > prefix.size &&
                normalizeSan(line.movesSan[prefix.size]) == target &&
                prefix.indices.all { normalizeSan(line.movesSan[it]) == prefix[it] }
        }
    }

    /**
     * Returns candidate next moves from the opening database matching the played SAN prefix.
     */
    fun continuations(playedSan: List<String>, currentPosition: ChessPosition): List<BookCandidate> {
        val prefix = playedSan.map(::normalizeSan)
        val grouped = linkedMapOf<String, MutableList<OpeningLine>>()
        for (line in lines) {
            if (line.movesSan.size <= prefix.size) continue
            val matches = prefix.indices.all { normalizeSan(line.movesSan[it]) == prefix[it] }
            if (matches) {
                val nextSan = line.movesSan[prefix.size]
                grouped.getOrPut(normalizeSan(nextSan)) { mutableListOf() }.add(line)
            }
        }
        return grouped.mapNotNull { (normSan, matchingLines) ->
            val move = currentPosition.parseSanMove(normSan) ?: return@mapNotNull null
            val displaySan = currentPosition.moveToSan(move)
            val count = matchingLines.size
            val w = matchingLines.sumOf { it.whiteWinPct } / count
            val d = matchingLines.sumOf { it.drawPct } / count
            val b = (100 - w - d).coerceAtLeast(0)
            BookCandidate(
                san = displaySan,
                uci = move.toUci(),
                lineCount = count,
                whiteWinPct = w,
                drawPct = d,
                blackWinPct = b,
                sampleOpening = matchingLines.first().name
            )
        }.sortedByDescending { it.lineCount }
    }
}
