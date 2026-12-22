        # ♟️ NeuroChess

**A chess engine and desktop chess application built from scratch in Java 25.**

<<<<<<< HEAD
NeuroChess combines a custom bitboard-based chess engine, an alpha-beta search system with configurable optimizations, and a JavaFX desktop interface with pixel-art graphics and selectable themes.
=======
The long-term goal is two selectable evaluators that can be compared on identical positions:
>>>>>>> fce9ca0 (quick fix)

The project has two planned engine variants:

<<<<<<< HEAD
- **NeuroChess Classic** — implemented. Uses a handcrafted evaluation function and configurable search algorithms.
- **NeuroChess Neural** — in development. The goal is to use a CNN evaluator trained with PyTorch and integrated into Java through ONNX Runtime.
=======
The desktop app currently uses the handcrafted evaluator and includes two switchable themes: Dungeon and Avengers.

| Avengers theme | Dungeon theme |
|---|---|
| ![NeuroChess Avengers theme](docs/screenshots/avengers.jpg) | ![NeuroChess Dungeon theme](docs/screenshots/dungeon.jpg) |
>>>>>>> fce9ca0 (quick fix)

---

## Features

<<<<<<< HEAD
- **Custom chess core:** Bitboard-based board representation, move generation, attack detection and make/unmake operations.
- **Complete chess rules:** Castling, en passant, promotions, check, checkmate, stalemate, repetition, the fifty-move rule and insufficient material.
- **Search engine:** Negamax, alpha-beta pruning, iterative deepening, quiescence search and transposition tables.
- **Configurable search:** Basic, Exact and Strong configurations with independently switchable search optimizations.
- **Move ordering:** MVV-LVA, transposition-table moves, killer moves and history heuristics.
- **Desktop application:** Human vs Engine and Human vs Human gameplay.
- **Custom interface:** Pixel-art chess pieces, animated moves, evaluation gauge and responsive JavaFX layout.
- **Themes:** Dungeon and Avengers(Civil War)-inspired themes, switchable while playing.
- **Automated testing:** 138 JUnit test cases.
=======
- **Complete chess rules** on a bitboard core: castling, en passant, promotions, check, pins, stalemate, fifty-move rule, threefold repetition and insufficient material.
- **Move generation validated with perft**: node counts match the published reference values on the start position (to depth 6) and five standard stress-test positions, at about 17 million nodes per second.
- **Search engine** with negamax and alpha-beta pruning, iterative deepening with time control, quiescence search, a transposition table (Zobrist hashing), MVV-LVA / killer / history move ordering, null-move pruning, late move reductions and check extensions.
- **Correctness first:** the exact search is checked against an unpruned minimax reference, and every heuristic that can change a score is switchable, so the exactness tests stay meaningful.
- **Playable desktop app:** human vs engine or human vs human, background engine thread, live evaluation gauge with mate display, move animation, undo, board flipping, captured-piece panel.
- **CSS-driven themes:** a theme is one CSS file that styles both the side panel and the canvas-drawn board. Two themes ship (Dungeon, Avengers), switchable live.
- **Responsive, crisp rendering:** the window scales from small laptops to fullscreen, the panel moves below the board on tall windows, and the pixel art is drawn in device pixels so it stays sharp on 125% and 150% displays.
- **138 automated JUnit test cases** (including each parameterized case).
>>>>>>> fce9ca0 (quick fix)

## Screenshots

<img width="1260" height="673" alt="avengers" src="https://github.com/user-attachments/assets/85337e16-fc76-4274-badc-f692daa3a39b" />

<img width="1264" height="674" alt="dungeon" src="https://github.com/user-attachments/assets/e5b223f3-fee6-4bed-ad11-737ff3148b08" />


## Tech Stack

| Area | Technology |
|---|---|
| Language | Java 25 |
| Desktop UI | JavaFX 25 |
| Build system | Maven |
| Testing | JUnit 5 |
| Chess representation | Bitboards |
| Search | Negamax + Alpha-Beta |
| Neural training (planned) | Python + PyTorch |
| Model deployment (planned) | ONNX Runtime |

---

## Getting Started

### Requirements

- JDK 25
- IntelliJ IDEA (recommended)
- Maven

### Run the application

1. Clone the repository:

   ```bash
   git clone https://github.com/DasaradhRamSingaluri/neurochess.git
   ```

2. Open the project in IntelliJ IDEA.
3. Configure JDK 25 and allow Maven to finish importing.
4. Run:

   ```text
   com.neurochess.ui.Launcher
   ```

   Use `Launcher`, rather than running `NeuroChessApp` directly, to avoid JavaFX runtime configuration issues.

### Run tests

Open `src/test/java` in IntelliJ IDEA, right-click and select **Run All Tests**.

---

## Project Architecture

```text
neurochess/
├── src/
│   ├── main/
│   │   ├── java/com/neurochess/
│   │   │   ├── core/
│   │   │   │   ├── Board
│   │   │   │   ├── Move
│   │   │   │   ├── MoveGenerator
│   │   │   │   ├── Attacks
│   │   │   │   └── Perft
│   │   │   │
│   │   │   ├── engine/
│   │   │   │   ├── Evaluator
│   │   │   │   ├── Searcher
│   │   │   │   ├── SearchConfig
│   │   │   │   ├── SearchResult
│   │   │   │   ├── TranspositionTable
│   │   │   │   └── Match
│   │   │   │
│   │   │   └── ui/
│   │   │       ├── Launcher
│   │   │       ├── NeuroChessApp
│   │   │       ├── BoardView
│   │   │       ├── ResponsiveLayout
│   │   │       ├── PixelSprites
│   │   │       └── ThemeManager
│   │   │
│   │   └── resources/
│   │       └── themes/
│   │           ├── base.css
│   │           ├── dungeon.css
│   │           ├── avengers.css
│   │           └── index.txt
│   │
│   └── test/java/com/neurochess/
│       ├── core/
│       ├── engine/
│       └── ui/
│
└── README.md
```

The `core` and `engine` packages have no JavaFX dependency. This keeps the chess logic independent of the desktop interface.

The UI requests legal moves from the chess engine rather than implementing chess rules itself.

---

## Chess Core

The chess engine uses a bitboard representation.

- Each square is represented by an integer from 0 to 63 (`a1 = 0`, `h8 = 63`).
- The board maintains twelve bitboards using `long[2][6]`.
- Moves are encoded into a single integer to reduce object allocation.
- Make/unmake operations update the board in place, avoiding expensive board copies during search.
- Attack detection uses precomputed knight, king and pawn tables, along with sliding-piece attack calculations.
- Zobrist hashing is updated incrementally during moves.

Draw detection includes repetition, insufficient material and the fifty-move rule.

## Perft Validation

Perft counts the number of legal positions reachable after a specified number of moves. It is used to validate move generation independently of the search algorithm.

The starting-position results:

| Depth | Expected nodes |
|---:|---:|
| 1 | 20 |
| 2 | 400 |
| 3 | 8,902 |
| 4 | 197,281 |
| 5 | 4,865,609 |
| 6 | 119,060,324 |

The test suite also covers Kiwipete and standard stress-test positions involving castling, en passant, promotions and pins.

<<<<<<< HEAD
The measured depth-six throughput was approximately 17 million nodes per second in the recorded benchmark.
=======
### Evaluation (`Evaluator` and `HandcraftedEvaluator`)

`Evaluator` is the injection point for position scoring; `Searcher` accepts an evaluator instance and defaults to `HandcraftedEvaluator`. The current implementation adds material (pawn 100, knight 320, bishop 330, rook 500, queen 900) to piece-square tables from the "Simplified Evaluation Function" (Chess Programming Wiki). The king switches to a centralising endgame table when combined non-pawn material is 2600 or less. Scores are in centipawns from the side-to-move perspective, and tests check colour-and-rank-mirrored positions and evaluator injection. A neural evaluator is planned, not yet implemented.

### Search (`Searcher`)

| Technique | What it does |
|---|---|
| Negamax with alpha-beta | Skips branches that cannot change the result |
| Iterative deepening and time control | Searches depth 1, 2, 3... under a time limit; the result of the last completed depth is returned; depth 1 always completes; the previous best move is searched first; `stop()` cancels from another thread |
| Quiescence search | At the depth limit keeps searching captures and promotions (with stand-pat) so positions are judged when quiet |
| Transposition table | Stores depth, score, bound type (exact / lower / upper) and best move per position; mate scores are adjusted by ply; deeper entries survive within a search |
| Move ordering | Table move, promotions, captures by MVV-LVA, killer moves, then history heuristic |
| Null-move pruning | Passes the turn at reduced depth; skipped in check, in pawn-only endings and after another null move |
| Late move reductions | Searches late quiet moves one ply shallower and re-searches them if they look good |
| Check extensions | One extra ply after a checking move (capped) |
| Draw detection | Repetition, insufficient material and the fifty-move rule score 0 |

`SearchConfig` switches features on and off, which is what makes the engine testable:

| Configuration | Features | Changes the score? |
|---|---|---|
| `basic` | MVV-LVA ordering only, no table | no |
| `exact` | + table, killers, history | no (verified against plain minimax) |
| `strong` | + null move, late move reductions, check extensions | possibly (heuristic) |

### Search benchmarks (start position)

Measured early on, before quiescence search, the transposition table and the pruning heuristics were added, to isolate the effect of move ordering:

| Depth | Nodes, no ordering | Nodes, MVV-LVA ordering | Reduction |
|---|---|---|---|
| 5 | 407,992 | 261,473 | about 36% |
| 6 | 3,572,068 | 2,322,399 | about 35% |

Current configurations (one recorded run of `Searcher.main()`):

| Depth | basic nodes / ms / approx. NPS | exact nodes / ms / approx. NPS | strong nodes / ms / approx. NPS |
|---|---:|---:|---:|
| 4 | 25,385 / 43 / 590k | 3,304 / 2 / 1.65M | 1,032 / 3 / 344k |
| 5 | 207,186 / 154 / 1.35M | 13,730 / 6 / 2.29M | 7,599 / 6 / 1.27M |
| 6 | 1,471,589 / 523 / 2.81M | 62,583 / 22 / 2.85M | 15,680 / 6 / 2.61M |

Timed-search results from the same benchmark session:

| Configuration | Time budget | Depth | Nodes | Approx. NPS |
|---|---:|---:|---:|---:|
| exact | 1 s | 8 | 2,805,760 | 2.78M |
| exact | 3 s | 9 | 8,696,832 | 2.90M |
| strong | 1 s | 10 | 1,632,256 | 1.63M |
| strong | 3 s | 12 | 6,774,784 | 2.26M |

These are environment-dependent measurements, not performance guarantees. Fixed-depth times are rounded to milliseconds (so NPS is approximate); timed searches report the requested budget, not the exact elapsed time. This is the first recorded run for the current search configurations, not a directly comparable evaluator-only benchmark.

### Engine-vs-engine match

`Match` plays the `strong` configuration (A) against the `exact` configuration (B) from 12 opening positions with both colours, at a fixed time per move, with draw rules and win adjudication (a lead of 7 pawns or more for several searches in a row). The Elo difference is computed from the score; with a few dozen games the error bar is roughly plus or minus 100 Elo. No verified match result has been recorded yet, so no outcome or Elo estimate is reported here. Both configurations currently use the default handcrafted evaluator; neural-vs-classic matches remain future work.
>>>>>>> fce9ca0 (quick fix)

---

## Evaluation Function

NeuroChess Classic currently uses a handcrafted evaluation function.

It includes:

- Material values:
  - Pawn: 100
  - Knight: 320
  - Bishop: 330
  - Rook: 500
  - Queen: 900
- Piece-square tables based on the Simplified Evaluation Function from the Chess Programming Wiki.
- A separate king piece-square table for the endgame.

The evaluation score is expressed from the perspective of the side to move.

The `Evaluator` interface allows alternative evaluation implementations without rewriting the search engine.

---

## Search Engine

The searcher uses negamax with alpha-beta pruning.

Its search features include:

| Technique | Purpose |
|---|---|
| Negamax + Alpha-Beta | Avoids searching branches that cannot affect the result |
| Iterative Deepening | Searches progressively deeper until the time limit |
| Quiescence Search | Continues tactical capture sequences beyond the nominal depth |
| Transposition Table | Reuses previously searched positions |
| Zobrist Hashing | Identifies board positions efficiently |
| MVV-LVA | Prioritizes promising captures |
| Killer Moves | Prioritizes quiet moves that previously caused cutoffs |
| History Heuristic | Learns which quiet moves are useful during a search |
| Null-Move Pruning | Uses a reduced search after a hypothetical pass |
| Late-Move Reductions | Searches selected late quiet moves at reduced depth |
| Check Extensions | Adds search depth after checking moves |

### Search Configurations

`SearchConfig` allows search features to be enabled or disabled independently.

| Configuration | Features | Search characteristics |
|---|---|---|
| Basic | MVV-LVA ordering | Baseline search |
| Exact | Basic + transposition table + killers + history | Avoids heuristic depth reductions and null-move pruning |
| Strong | Exact + null-move pruning + LMR + check extensions | More aggressive search optimizations |

The Exact configuration is tested against an unpruned minimax reference. Strong enables heuristics that can affect search results and therefore requires separate tactical and playing-strength evaluation.

---

## Search Benchmarks

The following results were recorded using `Searcher.main()` on the starting position.

### Fixed-depth search

| Depth | Basic nodes | Exact nodes | Strong nodes |
|---:|---:|---:|---:|
| 1 | 20 | 20 | 20 |
| 2 | 238 | 133 | 133 |
| 3 | 2,630 | 842 | 842 |
| 4 | 25,385 | 3,304 | 1,032 |
| 5 | 207,186 | 13,730 | 7,599 |
| 6 | 1,471,589 | 62,583 | 15,680 |

### Timed search

| Time limit | Configuration | Depth reached | Nodes searched | Nodes/second |
|---:|---|---:|---:|---:|
| 1 second | Exact | 8 | 2,322,432 | 2.28M |
| 1 second | Strong | 10 | 1,948,672 | 1.93M |
| 3 seconds | Exact | 9 | 8,630,272 | 2.88M |
| 3 seconds | Strong | 12 | 6,078,466 | 2.02M |

**Observations:**

- Exact searches substantially fewer nodes than Basic in the tested positions.
- Strong reduces node counts further through heuristic pruning.
- Strong reached greater nominal depths in the timed tests.
- Greater search depth and lower node count do not automatically prove stronger chess performance.

These are benchmark observations from the starting position, not a general playing-strength measurement. Results may vary with hardware, JVM warm-up, position and search configuration.

---

## Desktop Interface

The application uses JavaFX with a custom Canvas-based chessboard.

### Features

- Human vs Engine and Human vs Human modes.
- Background engine searching.
- Evaluation gauge with centipawn and mate-score display.
- Move animation and legal-move highlighting.
- Undo and board flipping.
- Responsive window layout.
- Pixel-art chess pieces.

### Controls

| Action | Control |
|---|---|
| Move | Click a piece, then a highlighted destination |
| Undo | Undo button or `Ctrl + Z` |
| New game | New game button or `Ctrl + N` |
| Flip board | Flip button or `Ctrl + F` |
| Fullscreen | `F11` |
| Exit fullscreen | `Esc` |
| Change theme | Theme dropdown |

### Themes

The application currently includes two themes:

- Dungeon
- Avengers-inspired

Themes are CSS-driven. Their colour definitions are shared between the JavaFX side panel and the Canvas-rendered board.

New themes can be added by creating a CSS file and registering its ID in `themes/index.txt`.

---

## Testing

<<<<<<< HEAD
The project currently has **138 automated JUnit test cases**.

| Area | Coverage |
|---|---|
| Core | Board representation, squares, moves and attack detection |
| Move generation | Legal moves, castling, en passant, promotions, pins and checks |
| Make/Unmake | Board restoration and move-state consistency |
| Perft | Standard reference-position node counts |
| Zobrist | Incremental hashing and transposition consistency |
| Draw rules | Repetition, insufficient material and fifty-move rule |
| Evaluator | Material scoring, side-to-move perspective and symmetry |
| Searcher | Alpha-beta, quiescence, move ordering, pruning and timed search |
| Transposition Table | Storage, probing, replacement and mate-score handling |
| UI | Pixel assets and theme validation |
=======
| Area | Test class | What it verifies |
|---|---|---|
| core | `SquareTest`, `BoardTest`, `MoveTest`, `AttacksTest` | Coordinates, FEN round trips and validation, move encoding, attack tables |
| core | `MoveGeneratorTest`, `LegalMoveTest` | Piece moves, promotions, en passant, castling rules, pins, check, checkmate, stalemate |
| core | `MakeUnmakeTest` | Move effects, and a make/unmake round trip over every move in five tricky positions |
| core | `PerftTest` | Node counts at several depths for six positions against published values |
| core | `ZobristTest` | The incremental hash equals a hash computed from scratch after every move and reply, including castling, en passant and promotion; transpositions hash equal |
| core | `DrawRulesTest`, `NullMoveTest` | Repetition counting and reset, dead positions, null-move undo and hash consistency |
| engine | `EvaluatorTest`, `EvaluatorInjectionTest` | Balanced start, side-to-move sign, piece-square effect, colour-mirror symmetry, evaluator injection |
| engine | `SearcherTest` | Mate in one, free material, no poisoned pawn, checkmate and stalemate results, alpha-beta equals unpruned minimax, quiescence equals an unpruned reference, ordering and table save nodes without changing scores, timed search and `stop()`, the strong configuration, taking a draw by repetition when losing |
| engine | `TranspositionTableTest` | Store, probe, replacement policy, mate-score adjustment |
| ui | `PixelAssetsTest`, `ThemeTest` | Sprite and font data are well formed; every theme loads and validates; a theme only needs to override what it changes |

The most recent IntelliJ JUnit regression run executed 138 tests: 138 passed, 0 failed, 0 skipped. The full Maven test lifecycle has not been verified.

## Design decisions
>>>>>>> fce9ca0 (quick fix)

---

## Known Limitations

- Quiescence search currently searches captures and promotions, but does not search checking moves.
- The handcrafted evaluation is relatively basic: it does not yet include detailed mobility, pawn-structure or king-safety evaluation.
- There is no opening book.
- Search is currently single-threaded.
- Moves are displayed in coordinate notation rather than standard algebraic notation.
- UI behaviour has been manually tested; automated UI testing is not yet implemented.

---

## Roadmap

<<<<<<< HEAD
### Completed

- [x] Bitboard chess core and legal move generation
- [x] FEN support and make/unmake operations
- [x] Perft validation
- [x] Classic handcrafted evaluator
- [x] Alpha-beta search and iterative deepening
- [x] Quiescence search and transposition table
- [x] Move-ordering heuristics
- [x] Configurable Basic, Exact and Strong search
- [x] JavaFX desktop application
- [x] Responsive pixel-art interface and themes
- [x] Evaluator interface and engine-vs-engine framework

### In Progress / Planned

- [ ] Generate a large chess-position dataset
- [ ] Train a CNN evaluator from scratch using PyTorch
- [ ] Export the trained model to ONNX
- [ ] Integrate ONNX Runtime into the Java engine
- [ ] Add selectable Classic and Neural engine modes
- [ ] Compare both evaluators using identical positions and time controls
- [ ] Improve evaluation with additional chess features
- [ ] Add standard algebraic notation
- [ ] Add game clocks and PGN import/export
- [ ] Implement UCI protocol support

---

## Design Philosophy

**Correctness before strength.**

NeuroChess was developed by validating the chess core independently before building the search engine.

The project separates:

- Chess rules from the user interface.
- Evaluation from search.
- Exact search optimizations from heuristic pruning.
- The current Classic engine from the planned Neural evaluator.

This architecture makes it possible to experiment with different evaluation functions and search strategies without rewriting the entire engine.
=======
- [x] Bitboard chess core, FEN, make/unmake, legal moves, perft validation
- [x] Classic engine: alpha-beta, iterative deepening, quiescence, transposition table, ordering heuristics, null move, reductions, extensions
- [x] Playable JavaFX app with evaluation gauge, animation, undo, flipping
- [x] CSS-driven theme system (Dungeon, Avengers) and a responsive layout
- [x] `Evaluator` interface and evaluator injection into `Searcher`
- [x] Engine-vs-engine harness for comparing search configurations with the handcrafted evaluator
- [ ] Python training pipeline and CNN evaluator (PyTorch, Kaggle GPU)
- [ ] ONNX export and Java integration for NeuroChess Neural mode
- [ ] Standard algebraic notation, game clocks, PGN import/export
- [ ] UCI protocol support
- [ ] More themes
>>>>>>> fce9ca0 (quick fix)

## Credits

- Piece-square tables: [Chess Programming Wiki – Simplified Evaluation Function](https://www.chessprogramming.org/Simplified_Evaluation_Function)
- Perft reference positions and chess-engine development resources: [Chess Programming Wiki](https://www.chessprogramming.org/)

---

**NeuroChess — Exploring the intersection of chess programming, search algorithms and neural evaluation.**
