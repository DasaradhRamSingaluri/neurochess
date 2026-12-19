# ♟️ NeuroChess

**A chess engine and desktop chess application built from scratch in Java 25.**

NeuroChess combines a custom bitboard-based chess engine, an alpha-beta search system with configurable optimizations, and a JavaFX desktop interface with pixel-art graphics and selectable themes.

The project has two planned engine variants:

- **NeuroChess Classic** — implemented. Uses a handcrafted evaluation function and configurable search algorithms.
- **NeuroChess Neural** — in development. The goal is to use a CNN evaluator trained with PyTorch and integrated into Java through ONNX Runtime.

---

## Features

- **Custom chess core:** Bitboard-based board representation, move generation, attack detection and make/unmake operations.
- **Complete chess rules:** Castling, en passant, promotions, check, checkmate, stalemate, repetition, the fifty-move rule and insufficient material.
- **Search engine:** Negamax, alpha-beta pruning, iterative deepening, quiescence search and transposition tables.
- **Configurable search:** Basic, Exact and Strong configurations with independently switchable search optimizations.
- **Move ordering:** MVV-LVA, transposition-table moves, killer moves and history heuristics.
- **Desktop application:** Human vs Engine and Human vs Human gameplay.
- **Custom interface:** Pixel-art chess pieces, animated moves, evaluation gauge and responsive JavaFX layout.
- **Themes:** Dungeon and Avengers(Civil War)-inspired themes, switchable while playing.
- **Automated testing:** 138 JUnit test cases.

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

The measured depth-six throughput was approximately 17 million nodes per second in the recorded benchmark.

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

## Credits

- Piece-square tables: [Chess Programming Wiki – Simplified Evaluation Function](https://www.chessprogramming.org/Simplified_Evaluation_Function)
- Perft reference positions and chess-engine development resources: [Chess Programming Wiki](https://www.chessprogramming.org/)

---

**NeuroChess — Exploring the intersection of chess programming, search algorithms and neural evaluation.**
