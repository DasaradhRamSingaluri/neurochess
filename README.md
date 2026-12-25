# NeuroChess

A chess engine and desktop game built from scratch in **Java 25** with **JavaFX**: bitboard move generation validated with perft, a search engine with alpha-beta pruning and modern pruning heuristics, and a resizable pixel-art UI with CSS-driven themes.

The long-term goal is two selectable evaluators that can be compared on identical positions:

- **NeuroChess Classic** (built): hand-written search with a handcrafted evaluation.
- **NeuroChess Neural** (planned): the same search driven by a CNN position evaluator trained in PyTorch and exported to ONNX.

The desktop app currently uses the handcrafted evaluator and includes two switchable themes: Dungeon and Avengers.

| Avengers theme | Dungeon theme |
|---|---|
| ![NeuroChess Avengers theme](docs/screenshots/avengers.jpg) | ![NeuroChess Dungeon theme](docs/screenshots/dungeon.jpg) |

---

## Highlights

- **Complete chess rules** on a bitboard core: castling, en passant, promotions, check, pins, stalemate, fifty-move rule, threefold repetition and insufficient material.
- **Move generation validated with perft**: node counts match the published reference values on the start position (to depth 6) and five standard stress-test positions, at about 17 million nodes per second.
- **Search engine** with negamax and alpha-beta pruning, iterative deepening with time control, quiescence search, a transposition table (Zobrist hashing), MVV-LVA / killer / history move ordering, null-move pruning, late move reductions and check extensions.
- **Correctness first:** the exact search is checked against an unpruned minimax reference, and every heuristic that can change a score is switchable, so the exactness tests stay meaningful.
- **Playable desktop app:** human vs engine or human vs human, background engine thread, live evaluation gauge with mate display, move animation, undo, board flipping, captured-piece panel.
- **CSS-driven themes:** a theme is one CSS file that styles both the side panel and the canvas-drawn board. Two themes ship (Dungeon, Avengers), switchable live.
- **Responsive, crisp rendering:** the window scales from small laptops to fullscreen, the panel moves below the board on tall windows, and the pixel art is drawn in device pixels so it stays sharp on 125% and 150% displays.
- **138 automated JUnit test cases** (including each parameterized case).

## Tech stack

| Area | Tool |
|---|---|
| Language | Java 25 (LTS) |
| UI | JavaFX 25 (Canvas, CSS) |
| Build | Maven |
| Tests | JUnit 5 |
| ML (planned) | PyTorch, ONNX, trained on Kaggle's free GPU |

## Running the project

1. Open the project in IntelliJ IDEA with JDK 25 and let Maven finish importing.
2. Run `com.neurochess.ui.Launcher` (not `NeuroChessApp`; the launcher avoids the "JavaFX runtime components are missing" error).
3. Run the tests from the `src/test/java` folder (right-click, Run All Tests).

Command-line tools (run each `main` from IntelliJ):

| Class | What it does |
|---|---|
| `Perft` | Counts positions to depth 6 from the start position and prints nodes per second |
| `Searcher` | Compares the basic, exact and strong search configurations by nodes and time, then runs timed searches |
| `Match` | Plays the strong configuration against the exact one and prints W/D/L and an Elo estimate. Optional arguments: rounds, milliseconds per move |

## Controls

| Action | How |
|---|---|
| Move | Click a piece, then a highlighted square (green gems = moves, red brackets = captures) |
| Undo | Undo button or `Ctrl+Z` (against the engine it steps back to your turn) |
| New game | New game button or `Ctrl+N` |
| Flip board | Flip button or `Ctrl+F` (the board also flips automatically when you play Black) |
| Import or export a game | Import PGN, Export PGN, and Save as Text buttons beside the Chronicle move list |
| Fullscreen | `F11` (`Esc` to leave). The window also minimizes, maximizes and resizes freely |
| Mode, side, think time, theme | Dropdowns in the side panel (the theme choice is remembered) |

---

## Architecture

```
src/
├── main/
│   ├── java/com/neurochess/
│   │   ├── core/     Side, PieceType, Square, Board, Move, Attacks, MoveGenerator, Perft
│   │   ├── engine/   Evaluator, Searcher, SearchConfig, SearchResult, TranspositionTable, Match
│   │   └── ui/       Launcher, NeuroChessApp, BoardView, ResponsiveLayout, CapturedPanel,
│   │                 PixelSprites, PixelFont, Theme, ThemeManager
│   └── resources/themes/   base.css, dungeon.css, avengers.css, index.txt
└── test/java/com/neurochess/
    ├── core/     Square, Board, Move, Attacks, MoveGenerator, MakeUnmake, LegalMove, Perft,
    │             Zobrist, DrawRules, NullMove tests
    ├── engine/   Evaluator, Searcher, TranspositionTable tests
    └── ui/       PixelAssets, Theme tests
```

`core` and `engine` have no JavaFX dependency, so the chess logic and search can be tested and reused independently of the UI. The UI never decides whether a move is legal: it asks `MoveGenerator` for the legal moves and derives everything from that list.

### Chess core (`core`)

- **Squares and bitboards.** Squares are ints 0-63 (a1 = 0, h8 = 63). `Board` keeps 12 bitboards (`long[2][6]`) plus castling rights, en passant square and clocks. Bitwise operations make move generation and attack detection fast.
- **Moves are packed into a single `int`** (6 bits from, 6 bits to, 4 bits of flags for captures, promotions, castling, en passant), so move lists need no allocation.
- **Make / unmake in place.** `makeMove` records everything needed to undo the move on a history stack, so search never copies the board. Castling rights use a per-square mask table, and en passant removes the pawn behind the destination square.
- **Attack detection works backwards** from the target square, intersecting precomputed knight, king and pawn tables and ray-walked slider attacks with the attacker's pieces.
- **Legal moves** are the pseudo-legal moves that do not leave the mover's king attacked. Castling additionally requires the king not to be in check and not to cross an attacked square.
- **Zobrist hashing** is updated incrementally by `makeMove` / `unmakeMove`. The en passant file is hashed only when an enemy pawn can actually capture, so positions that are really identical hash the same.
- **Draw rules:** `repetitionCount()` scans the history back to the last irreversible move, `isInsufficientMaterial()` covers K vs K, K+minor vs K and same-colour bishops, plus the fifty-move rule.
- **Null move** (`makeNullMove` / `unmakeNullMove`) passes the turn for null-move pruning.

### Perft validation

Perft counts every leaf position reachable in exactly *n* legal moves. The totals for well-known positions are published, so matching them is strong evidence that move generation is right. All counts below match the reference values.

| Depth | Nodes (start position) |
|---|---|
| 1 | 20 |
| 2 | 400 |
| 3 | 8,902 |
| 4 | 197,281 |
| 5 | 4,865,609 |
| 6 | 119,060,324 (about 17 M nodes/s, single thread) |

The test suite also checks Kiwipete, the endgame position (Position 3), and Positions 4, 5 and 6, which stress castling, en passant, promotions and pins. `Perft.divide` prints the count under each root move, which pinpoints a faulty move when a total is wrong.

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

---

## User interface

- **Board.** A `Canvas`-based `BoardView` with two layers: a static layer (wall, frame, tiles, coordinates) redrawn only on resize, flip or theme change, and a dynamic layer (highlights, pieces, hints, animation). Pieces are 16x16 sprites drawn by hand in code, recoloured per theme.
- **Crisp at any scaling.** All drawing happens in device pixels (the graphics context is scaled by the inverse of the window's render scale), sprite pixels are whole device pixels, and image smoothing is off, so the art is never resampled on 125% or 150% displays.
- **Engine on a background thread.** Each search runs on its own board (the game replayed from the start), so the UI board is never touched. A search id discards stale results when you undo, start a new game, or move. In human vs human the engine runs a short background analysis to drive the evaluation gauge.
- **Evaluation gauge and readout.** A gauge beside the board, the score in the panel, and mate scores shown as `+M3` or `-M2`. At the end of a game it shows the result (`1-0`, `0-1`, `1/2-1/2`).
- **Responsive layout (`ResponsiveLayout`).** On a wide window the board fills the left and the panel sits on the right (a clamped fraction of the width). On a tall or narrow window the panel moves below the board. The panel scrolls when it does not fit, and the base font scales with the window. The initial window size comes from the screen's usable area, so it always fits.

### Themes

A theme is a CSS file. Its `-nc-*` declarations are used twice: JavaFX applies them to the side panel as looked-up colours (through `base.css`), and a small parser reads the same file to colour the canvas-drawn board.

```
resources/themes/
├── base.css       panel structure; every colour is a -nc-* variable
├── dungeon.css    the default theme; also supplies any value another theme leaves out
├── avengers.css
└── index.txt      one theme id per line
```

Each theme is validated when it loads; a theme with a bad value is skipped with a message naming the value instead of crashing the app.

**Adding a theme:**

1. Copy `dungeon.css` to `themes/forest.css` and keep only the values you want to change (everything else falls back to Dungeon).
2. Add `forest` to `themes/index.txt`.
3. Run the app and pick it in the Theme dropdown.

What a theme can control:

| Area | Tokens (all prefixed `-nc-`) |
|---|---|
| Text | `name`, `title-text`, `subtitle-text` |
| Side panel | `window-bg`, `panel-bg`, `border-light`, `border-dark`, `text`, `accent`, `button-*`, `field-*`, `list-*`, and more |
| Background wall | `wall-style` (`"brick"` or `"grid"`), `wall-1` to `wall-4`, `wall-line`, `wall-light`, `wall-glow`, `wall-vignette` |
| Frame | `frame`, `frame-grain-*`, `frame-outline`, `frame-stripe`, `inlay`, `inlay-dark`, `stud*` (including a glow) |
| Tiles | `tile-light`, `tile-dark`, `tile-noise` (0 to 1), `tile-cracks` (0 or 1), `tile-inset`, `tile-bevel-*` |
| Highlights | `last-move`, `selected`, `check`, `hint`, `capture-hint`, `hover`, and their borders |
| Gauge and text | `eval-*`, `coord`, `coord-shadow`, `piece-shadow` |
| Pieces | `white-*` and `black-*` (outline, body, highlight, shade) |

Board colours must be plain colours (`#rrggbb` or `rgba(...)`). Any normal CSS rules written after the values (fonts, effects) override `base.css` for that theme, which is how Avengers sets its fonts and panel glow.

The Avengers theme is a colour-inspired homage (tech HUD wall, red and gold metal frame, arc-reactor studs, heroes in red and gold against purple enemies). It uses no logos or official artwork.

---

## Tests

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

- **Perft before search.** Move generation was proven correct against published counts before any search code was written.
- **Exactness is tested, heuristics are isolated.** Features that cannot change a score (ordering, the table, killers, history) are compared against a plain minimax reference. Features that can (null move, reductions, extensions) sit behind `SearchConfig` and are covered by tactical and node-count tests plus engine-vs-engine matches.
- **Themes as data.** Colours live in CSS files, not code, so a new look needs no Java changes.
- **Device-pixel rendering.** Drawing in device pixels with integer sprite scales avoids the blur that appears when a canvas is scaled by a fractional display factor.

## Known limitations

- Quiescence search does not search checks, so it can miss tactics that need a checking move at the horizon.
- The evaluation is basic (material and piece-square tables only; no mobility, pawn structure or king safety terms), and there is no opening book.
- The search is single-threaded.
- The move list uses coordinate notation (`e2e4`) rather than standard algebraic notation.
- The UI has no automated tests; it was verified by playing scripted checks (fool's mate, castling, en passant, promotion, undo, resizing).

## Roadmap

- [x] Bitboard chess core, FEN, make/unmake, legal moves, perft validation
- [x] Classic engine: alpha-beta, iterative deepening, quiescence, transposition table, ordering heuristics, null move, reductions, extensions
- [x] Playable JavaFX app with evaluation gauge, animation, undo, flipping
- [x] CSS-driven theme system (Dungeon, Avengers) and a responsive layout
- [x] `Evaluator` interface and evaluator injection into `Searcher`
- [x] Engine-vs-engine harness for comparing search configurations with the handcrafted evaluator
- [ ] Python training pipeline and CNN evaluator (PyTorch, Kaggle GPU)
- [ ] ONNX export and Java integration for NeuroChess Neural mode
- [x] PGN import into the board and move list
- [x] PGN export from the move list in standard algebraic notation
- [x] Plain-text game export from the Chronicle move list
- [ ] Standard algebraic notation in the live move list, game clocks
- [ ] UCI protocol support
- [ ] More themes

## Credits

- Piece-square tables follow the "Simplified Evaluation Function" and the perft reference values come from the Chess Programming Wiki.
