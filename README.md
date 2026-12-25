# ♟️ NeuroChess

**A chess engine and desktop chess application built from scratch in Java 25.**

NeuroChess combines a custom bitboard-based chess engine, an alpha-beta search system with configurable optimizations, and a JavaFX desktop interface with pixel-art graphics and selectable themes.

The engine supports two interchangeable evaluators:

- **Handcrafted evaluator** — a classical evaluation function used by default.
- **Neural evaluator** — a trained CNN loaded from ONNX and run through ONNX Runtime. It implements the same evaluator interface and can be selected in the desktop app or used in engine matches.

---

## Features

- **Custom chess core:** Bitboard-based board representation, move generation, attack detection and make/unmake operations.
- **Complete chess rules:** Castling, en passant, promotions, check, checkmate, stalemate, repetition, the fifty-move rule and insufficient material.
- **Search engine:** Negamax, alpha-beta pruning, iterative deepening, quiescence search and transposition tables.
- **Configurable search:** Basic, Exact and Strong configurations with independently switchable search optimizations.
- **Move ordering:** MVV-LVA, transposition-table moves, killer moves and history heuristics.
- **Neural evaluator:** A residual CNN trained from scratch on 40M Stockfish-labelled positions, exported to ONNX, and integrated with the search engine.
- **Desktop application:** Human vs Human, Human vs Classic engine, and Human vs Neural engine modes.
- **Game clocks:** 5+3, 3+0 and 10+0 time controls, with Fischer increments and timeout adjudication.
- **Custom interface:** Pixel-art chess pieces, animated moves, evaluation gauge and responsive JavaFX layout.
- **Themes:** Dungeon and Avengers(Civil War)-inspired themes, switchable while playing.
- **Game records:** Import PGN and export PGN or a text move list.
- **Automated testing:** JUnit 5 tests for core rules, search, evaluators, themes and assets.

## Screenshots

<img width="1366" height="730" alt="CivilWar" src="https://github.com/user-attachments/assets/35372090-c273-43c4-be7f-5b2b00f64ca7" />

<img width="1366" height="726" alt="dungeon" src="https://github.com/user-attachments/assets/1ac31994-5236-4e30-a9f9-b73aaf974439" />



## Tech Stack

| Area | Technology |
|---|---|
| Language | Java 25 |
| Desktop UI | JavaFX 25 |
| Build system | Maven |
| Testing | JUnit 5 |
| Chess representation | Bitboards |
| Search | Negamax + Alpha-Beta |
| Neural training | Python + PyTorch (Kaggle GPU) |
| Model deployment | ONNX + ONNX Runtime 1.20.0 |

---

## Getting Started

### Requirements

- JDK 25
- Maven 3.x, or IntelliJ IDEA with Maven support

### Run the application

1. Clone the repository:

   ```bash
   git clone https://github.com/DasaradhRamSingaluri/neurochess.git
   ```

2. Open the project in IntelliJ IDEA, configure JDK 25, and allow Maven to finish importing.
3. Run the application with Maven:

   ```shell
   mvn clean javafx:run
   ```

   Alternatively, run `com.neurochess.ui.Launcher` from IntelliJ. Use `Launcher`, rather than running `NeuroChessApp` directly, to start JavaFX correctly.

The app opens in **Human vs Classic engine** mode with the handcrafted evaluator by default. The mode dropdown includes **Human vs Neural engine**, which selects the neural evaluator without requiring a VM option. To preserve compatibility with evaluator selection through the JVM property, set `-Deval=neuro` in the `Launcher` run configuration; this makes the default engine use neural evaluation as well. With no property or `-Deval=hand`, the default evaluator is handcrafted.

### Run tests

Run the test suite with Maven:

```shell
mvn test
```

Alternatively, open `src/test/java` in IntelliJ IDEA and select **Run All Tests**.

---

## Project Architecture

```text
neurochess/
├── src/
│   ├── main/
│   │   ├── java/com/neurochess/
│   │   │   ├── core/
│   │   │   │   ├── Board
│   │   │   │   ├── GameClock
│   │   │   │   ├── Move
│   │   │   │   ├── MoveGenerator
│   │   │   │   ├── Attacks
│   │   │   │   ├── Perft
│   │   │   │   ├── PgnImporter
│   │   │   │   └── PgnExporter
│   │   │   │
│   │   │   ├── engine/
│   │   │   │   ├── Evaluator
│   │   │   │   ├── Searcher
│   │   │   │   ├── SearchConfig
│   │   │   │   ├── SearchResult
│   │   │   │   ├── TranspositionTable
│   │   │   │   ├── Match
│   │   │   │   └── MatchNeuralVsClassical
│   │   │   │
│   │   │   ├── ml/
│   │   │   │   ├── NeuroEvaluator
│   │   │   │   ├── NeuroEvaluatorAdapter
│   │   │   │   └── NeuroEvaluatorParityCheck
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
│   │       ├── neurochess.onnx          (trained neural evaluator)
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

### Classic (handcrafted)

The handcrafted evaluator is the default evaluation function. It is also used by the **Human vs Classic engine** mode unless the JVM property `-Deval=neuro` is set.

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

### Neural (CNN)

The trained CNN is loaded from the classpath resource `neurochess.onnx` through ONNX Runtime. `NeuroEvaluatorAdapter` implements the engine's `Evaluator` interface, so the existing searcher can use either evaluator. See [Neural Evaluator](#neural-evaluator) below for the model and encoding details.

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

## Neural Evaluator

The neural evaluator is a convolutional network that predicts the evaluation of a position directly from the board. It is trained to imitate deep Stockfish evaluations and can replace the handcrafted evaluator inside the same search. The exported `neurochess.onnx` model is bundled in `src/main/resources`; Java inference uses ONNX Runtime. Scores are converted to centipawns from the side-to-move perspective, matching the engine's `Evaluator` contract.

### Dataset

| Property | Value |
|---|---|
| Source | [Lichess open evaluation database](https://database.lichess.org/) (positions evaluated with Stockfish) |
| Size | 40,000,000 positions |
| Label quality | Evaluations with search depth 20 or higher; the deepest evaluation of each position is used |
| Position filter | Quiet positions only: not in check, and the best move is not a capture or promotion |
| Excluded | Forced-mate evaluations and extreme scores (beyond ±3000 centipawns) |
| Split | 98% train / 1% validation / 1% test, assigned by a hash of the position |

Quiet positions are used because the engine's quiescence search resolves captures before the evaluator is called.

Storage is kept compact by bit-packing each position into 128 bytes (about 5 GB for the full dataset), which is unpacked on the GPU during training.

### Input encoding

Each position is encoded as 16 planes of 8×8, always from the point of view of the side to move:

| Planes | Meaning |
|---|---|
| 0–5 | Side to move: pawns, knights, bishops, rooks, queens, king |
| 6–11 | Opponent: pawns, knights, bishops, rooks, queens, king |
| 12–13 | Side to move: king-side and queen-side castling rights |
| 14–15 | Opponent: king-side and queen-side castling rights |

When Black is to move, the board is flipped vertically and the colours are swapped, so the network always sees the position as if White were to move. `NeuroEvaluatorParityCheck` prints Java model outputs for sample positions to support encoder/model parity checks.

### Model

| Property | Value |
|---|---|
| Architecture | Residual CNN: 10 residual blocks, 128 channels, value head with two fully connected layers |
| Parameters | about 3.0 million |
| Output | A value in (−1, 1), equal to `tanh(centipawns / 400)`; centipawns are recovered as `400 · atanh(value)` |
| Loss | Mean squared error |
| Optimizer | AdamW with a one-cycle learning-rate schedule |
| Techniques | Mixed precision, exponential moving average of the weights, left–right mirror augmentation (only in positions with no castling rights) |
| Training | About 9 hours on a single Kaggle GPU, 8 epochs over the training split |

### Results

Measured on the held-out test split (400,439 positions):

| Metric | Neural CNN | Material-only baseline |
|---|---:|---:|
| Correlation with Stockfish evaluation | **0.893** | 0.440 |
| Mean squared error (tanh space) | 0.0376 | — |

**Caveats:**

- The split is made by position hash, and the source database has no game identifiers. Near-identical positions from the same game can appear in both the training and test sets, so the test figures are probably slightly optimistic.
- Correlation with Stockfish measures how well the network imitates the evaluation of positions like those in the training data. It is not a measurement of playing strength; a match runner is available, but its short smoke run is not a reliable rating.
- Positions that look nothing like the training data, such as bare-king endgames, give unreliable scores. Mate scores and such endings are left to the search.

### Integration status

- [x] Dataset built and labelled
- [x] Model trained and exported to ONNX (`neurochess.onnx`)
- [x] ONNX Runtime inference integrated through `NeuroEvaluatorAdapter` and the `Evaluator` interface
- [x] Evaluator injection supported by `Searcher`
- [x] Neural engine mode available in the desktop app
- [x] Neural-vs-classical match runner available
- [ ] Run broader, repeatable playing-strength and inference-performance benchmarks

The model also supports batched raw inference, but the current search evaluates positions one at a time. Search strength and inference speed depend on the model, position, hardware and time control; the recorded short match is a smoke test, not a statistically meaningful strength rating.

### Run a neural-vs-classical match

Run `com.neurochess.engine.MatchNeuralVsClassical` from IntelliJ. It uses `SearchConfig.strong(20)`, gives each engine 500 ms per move, and plays 24 games across 12 opening positions with colours swapped. The neural adapter is closed automatically when the match finishes.

---

## Desktop Interface

The application uses JavaFX with a custom Canvas-based chessboard.

### Features

- Human vs Human, Human vs Classic engine and Human vs Neural engine modes.
- Lichess-style 5+3, 3+0 and 10+0 clocks, plus unlimited play, with Fischer increments and timeout adjudication.
- Clock-aware engine time allocation and a 100 ms clock display refresh.
- Background engine searching.
- Evaluation gauge with centipawn and mate-score display.
- Move animation and legal-move highlighting.
- Undo and board flipping.
- Responsive window layout.
- Pixel-art chess pieces.
- PGN import, PGN export and plain-text game export.

### Time Controls

Choose a time control from the right-hand panel before starting a game:

| Control | Starting time per side | Increment per move |
|---|---:|---:|
| `5+3` | 5 minutes | 3 seconds |
| `3+0` | 3 minutes | None |
| `10+0` | 10 minutes | None |
| `Unlimited` | No clock | None |

The selected control applies to Human vs Human, Human vs Classic engine and Human vs Neural engine games. A new game resets both clocks, and White's clock starts immediately. After each move, the mover receives the control's increment (if any) and the opponent's clock starts. The clocks are displayed beside each other, the active side is highlighted, and the display refreshes every 100 ms; below 20 seconds it shows tenths of a second. Unlimited play hides the clocks and does not enforce timeouts.

<img width="328" height="134" alt="mode" src="https://github.com/user-attachments/assets/23b8bed2-f901-40f9-aeb2-6c7b55bce6f3" />


Clock bookkeeping lives in the JavaFX-independent `com.neurochess.core.GameClock` and measures elapsed time with `System.nanoTime()`. It also supports an optional delay for callers, though the desktop time controls currently use no delay. If a player flags, the game ends with a win for the opponent, unless the opponent has insufficient mating material, in which case it is a draw.

During a timed game, the engine's search budget is based on its clock: approximately `remaining time / 20 + half the increment`, capped at 5 seconds and at the remaining time minus a 100 ms safety margin. A hard search deadline enforces that limit. In Unlimited mode, engine moves use a fixed 1-second search budget.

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
| Choose a time control | Time control dropdown |

<img width="158" height="153" alt="timecontrol" src="https://github.com/user-attachments/assets/95d02825-2b8a-4435-882c-947ceb5a39ff" />


### Themes

The application currently includes two themes:

- Dungeon
- Avengers-inspired

Themes are CSS-driven. Their colour definitions are shared between the JavaFX side panel and the Canvas-rendered board.

New themes can be added by creating a CSS file and registering its ID in `themes/index.txt`.

---

## Testing

The project has JUnit 5 tests covering the following areas:

| Area | Coverage |
|---|---|
| Core | Board representation, game clocks, squares, moves, attack detection and PGN import |
| Move generation | Legal moves, castling, en passant, promotions, pins and checks |
| Make/Unmake | Board restoration and move-state consistency |
| Perft | Standard reference-position node counts |
| Zobrist | Incremental hashing and transposition consistency |
| Draw rules | Repetition, insufficient material and fifty-move rule |
| Evaluator | Material scoring, side-to-move perspective, symmetry and evaluator injection |
| Searcher | Alpha-beta, quiescence, move ordering, pruning and timed search |
| Transposition Table | Storage, probing, replacement and mate-score handling |
| UI | Pixel assets and theme validation |

---

## Known Limitations

- Quiescence search currently searches captures and promotions, but does not search checking moves.
- The handcrafted evaluation is relatively basic: it does not yet include detailed mobility, pawn-structure or king-safety evaluation.
- Neural evaluation is integrated, but its playing strength has not been established with a broad, repeatable match suite.
- The neural evaluator was trained on quiet middlegame-style positions; scores may be unreliable on positions far outside that training distribution.
- There is no opening book.
- Search is currently single-threaded.
- The on-screen move list uses coordinate notation; PGN export uses standard algebraic notation.
- UI gameplay is manually tested; automated end-to-end UI interaction tests are not implemented.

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
- [x] ONNX Runtime neural evaluator integration
- [x] Selectable neural engine mode in the desktop app
- [x] PGN import and PGN/text export
- [x] Monotonic Fischer/Bronstein game clocks and clock-aware engine deadlines
- [x] Generate a large chess-position dataset (40M Stockfish-evaluated positions)
- [x] Train a CNN evaluator from scratch using PyTorch
- [x] Export the trained model to ONNX

### In Progress / Planned

- [ ] Add the training and dataset scripts to the repository
- [ ] Run broader, repeatable evaluator-strength and inference-performance comparisons
- [ ] Improve evaluation with additional chess features
- [ ] Show standard algebraic notation in the on-screen move list
- [ ] Implement UCI protocol support

---

## Design Philosophy

**Correctness before strength.**

NeuroChess was developed by validating the chess core independently before building the search engine.

The project separates:

- Chess rules from the user interface.
- Evaluation from search.
- Exact search optimizations from heuristic pruning.
- The current Classic engine from the Neural evaluator.

This architecture makes it possible to experiment with different evaluation functions and search strategies without rewriting the entire engine.

## Credits

- Piece-square tables: [Chess Programming Wiki – Simplified Evaluation Function](https://www.chessprogramming.org/Simplified_Evaluation_Function)
- Perft reference positions and chess-engine development resources: [Chess Programming Wiki](https://www.chessprogramming.org/)
- Training data: [Lichess open database](https://database.lichess.org/) evaluations (CC0), produced with Stockfish
- Engine used for labelling checks: [Stockfish](https://stockfishchess.org/)

---

**NeuroChess — Exploring the intersection of chess programming, search algorithms and neural evaluation.**
