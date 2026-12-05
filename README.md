# NeuroChess

A chess engine and desktop app built from scratch in **Java 25** with a **JavaFX** interface. The long-term goal is two selectable engines that can be compared on identical positions:

- **NeuroChess Classic**: hand-written search (negamax, alpha-beta pruning) with a handcrafted evaluation.
- **NeuroChess Neural**: the same search driven by a CNN position evaluator trained in PyTorch and exported to ONNX.

This README documents what exists **today**. Planned work is listed separately at the bottom and is not implemented yet.

---

## Highlights

- Bitboard chess core with full rules: castling, en passant, promotions, check and pins.
- **Move generation validated with perft**: node counts match the published reference values on the start position (to depth 6) and five standard stress-test positions.
- About **17 million nodes/second** on the depth-6 start-position perft (single-threaded, measured on the author's laptop; JIT warm-up makes shallow depths look slower).
- **Playable JavaFX app** (human vs human for now): click-to-move, legal-move hints, check and last-move highlighting, promotion dialog, undo, move list, and checkmate/stalemate/fifty-move detection.
- 67 automated JUnit tests.

## Tech stack

| Area | Tool |
|---|---|
| Language | Java 25 (LTS) |
| UI | JavaFX 25 |
| Build | Maven |
| Tests | JUnit 5 |
| ML (planned) | PyTorch, ONNX, trained on Kaggle's free GPU |

## Current status

| Step | Description | Status |
|---|---|---|
| 1-2 | Architecture decisions, environment setup | Done |
| 3 | JavaFX shell with a static board | Done |
| 4.1 | `Side`, `PieceType`, `Square` | Done |
| 4.2 | Bitboard `Board` with FEN load/save | Done |
| 4.3 | `Move` encoding and `Attacks` tables | Done |
| 4.4 | Pseudo-legal move generation | Done |
| 4.5 | Make/unmake move and legal-move generation | Done |
| 4.6 | Perft validation | Done |
| UI | JavaFX board connected to the real `Board` (human vs human) | Done |
| Next | Classic engine: evaluation and search | Next |

## Project structure

```
src/
├── main/java/com/neurochess/
│   ├── core/    Side, PieceType, Square, Board, Move, Attacks, MoveGenerator, Perft
│   └── ui/      Launcher, NeuroChessApp
└── test/java/com/neurochess/core/
                 SquareTest, BoardTest, MoveTest, AttacksTest,
                 MoveGeneratorTest, MakeUnmakeTest, LegalMoveTest, PerftTest
```

The `core` package has no JavaFX dependency, so the chess logic can be tested and reused independently of the UI.

## Running the project

- **Run the app:** open the project in IntelliJ IDEA with JDK 25, let Maven finish importing, then run `Launcher.main()`.
- **Run the tests:** right-click the `src/test/java` folder and choose Run All Tests, or use the Maven tool window (`Lifecycle > test`).
- **Run the perft benchmark:** run `Perft.main()`. It prints node counts, time and nodes/second for depths 1-6 from the start position. Run it two or three times, because the first run includes JVM warm-up.

---

## Core concepts used throughout

### Square indexing

Squares are plain `int` values from 0 to 63 with **a1 = 0, h1 = 7, a8 = 56, h8 = 63**.

```
rank 8 | 56 57 58 59 60 61 62 63
rank 7 | 48 49 50 51 52 53 54 55
  ...
rank 1 |  0  1  2  3  4  5  6  7
          a  b  c  d  e  f  g  h
```

`file = sq & 7`, `rank = sq >> 3`, and `sq = rank * 8 + file`.

### Bitboards

A bitboard is a 64-bit `long` where **bit *n* is 1 if a piece occupies square *n***. Move generation then becomes fast bitwise work:

- `a | b` combines sets of squares, `a & b` intersects them, and `a & ~b` removes squares.
- `1L << sq` is a mask for a single square.
- To loop over every set bit:

```java
while (bb != 0) {
    int sq = Long.numberOfTrailingZeros(bb); // index of the lowest set bit
    bb &= bb - 1;                            // clear that bit
    // ... use sq
}
```

### Pseudo-legal vs legal moves

A **pseudo-legal** move obeys how the piece moves but may leave the mover's own king in check. A **legal** move does not.

- `MoveGenerator.generate` produces pseudo-legal moves (fast, used as the first stage).
- `MoveGenerator.generateLegal` filters them by making each move, checking whether the mover's king is attacked, and unmaking it.

---

## `com.neurochess.core`

### `Side`

An enum with `WHITE` and `BLACK`.

- `opposite()` returns the other side.
- `ordinal()` (0 for white, 1 for black) is used as the array index for per-side data in `Board` and `Attacks`.

### `PieceType`

An enum with `PAWN, KNIGHT, BISHOP, ROOK, QUEEN, KING` and the constant `COUNT = 6`.

The declaration order matters. It matches the piece string `"pnbrqk"` in `Board`, and `Move.promotionType` relies on knight, bishop, rook, queen being consecutive.

### `Square`

A static utility class (no instances) for converting between square numbers and coordinates.

| Method | Purpose |
|---|---|
| `of(file, rank)` | Build a square index from 0-based file and rank |
| `file(sq)`, `rank(sq)` | Extract coordinates |
| `name(sq)` | Convert to text, e.g. `28` becomes `"e4"` |
| `parse(name)` | Convert text to an index; throws `IllegalArgumentException` for invalid input |
| `NONE` | The value `-1`, used when there is no square (for example, no en passant target) |

### `Board`

The position. Piece placement is stored as **12 bitboards**: `long[2][6]`, indexed by side and piece type. It also holds the game state:

- `sideToMove`
- `castlingRights`: a 4-bit mask (`WHITE_KINGSIDE = 1`, `WHITE_QUEENSIDE = 2`, `BLACK_KINGSIDE = 4`, `BLACK_QUEENSIDE = 8`)
- `enPassantSquare` (`Square.NONE` if there is none)
- `halfmoveClock` and `fullmoveNumber`

**Position access and I/O**

| Method | Purpose |
|---|---|
| `startPosition()` | Returns the standard starting position |
| `fromFen(String)` | Parses a FEN string; validates ranks, piece letters, side to move, castling field and en passant square, and throws `IllegalArgumentException` on malformed input |
| `toFen()` | Serialises the position back to FEN. A FEN round trip returns the identical string, which the tests verify |
| `pieces(side, type)` | The bitboard for one piece type of one side |
| `occupancy(side)` / `occupancy()` | All squares occupied by one side / by both |
| `pieceCharAt(sq)` | `'P'`, `'n'`, etc. (uppercase = white), or `'.'` if empty |
| `kingSquare(side)` | The king's square, found with `numberOfTrailingZeros` |
| `toString()` | ASCII board for debugging |

**Attack and check detection**

`isSquareAttacked(sq, by)` works backwards from the target square instead of generating every enemy move:

1. A pawn pattern from `sq` using the *opposite* side's pawn direction, intersected with the attacker's pawns. If they overlap, a pawn attacks `sq`.
2. Knight and king patterns from `sq`, intersected with the attacker's knights and king.
3. Bishop-style rays from `sq` (stopping at blockers), intersected with the attacker's bishops and queens.
4. Rook-style rays from `sq`, intersected with the attacker's rooks and queens.

If any intersection is non-empty, the square is attacked. `isInCheck(side)` applies this to that side's king square (and returns `false` if the board has no king, which keeps test positions simple).

**Making and unmaking moves**

`makeMove(int move)` applies a move in place, and `unmakeMove(int move)` reverses it exactly. This is much faster than copying the board, which matters because search will do it millions of times.

`makeMove` steps:

1. Find the moving piece type and record the **undo information** in a history stack: the previous castling rights, en passant square, halfmove clock and the captured piece type (or -1). The stack is four `int[MAX_PLY]` arrays indexed by the current ply, with `MAX_PLY = 1024`.
2. **Remove the captured piece.** For en passant, the captured pawn is *not* on the destination square; it sits one rank behind it (`to - 8` for white, `to + 8` for black).
3. **Move the piece**, swapping in the promoted piece type if the move is a promotion.
4. **Castling:** also move the rook (h-file to f-file for kingside, a-file to d-file for queenside).
5. **Update castling rights** with a lookup table, `CASTLING_MASK`. Every square stores which rights survive a move from or to it (for example e1 clears both white rights, h8 clears black kingside). One line, `rights &= MASK[from] & MASK[to]`, handles king moves, rook moves and rooks being captured on their home squares.
6. **En passant square:** set to the skipped square after a double pawn push, otherwise cleared.
7. **Clocks and turn:** the halfmove clock resets on a pawn move or capture, the fullmove number increments after Black moves, and the side to move flips.

`unmakeMove` mirrors this in reverse: restore the saved state from the history stack, pick the piece up from the destination (turning a promoted piece back into a pawn), put the rook back after castling, and restore any captured piece, using the en passant square rule above where needed.

### `Move`

A move is packed into a single **`int`** so move lists are fast and allocation-free.

```
bits  0-5   from square (0-63)
bits  6-11  to square   (0-63)
bits 12-15  flags
```

| Flag | Value | Meaning |
|---|---|---|
| `QUIET` | 0 | Normal non-capturing move |
| `DOUBLE_PUSH` | 1 | Pawn moves two squares |
| `KING_CASTLE` / `QUEEN_CASTLE` | 2 / 3 | Castling |
| `CAPTURE` | 4 | Normal capture |
| `EN_PASSANT` | 5 | En passant capture |
| `PROMO_KNIGHT` ... `PROMO_QUEEN` | 8-11 | Promotion without capture |
| `PROMO_*_CAPTURE` | 12-15 | Promotion with capture |

The flags follow a pattern so tests are simple bit checks: **bit 2 (value 4) means capture** and **bit 3 (value 8) means promotion**. For promotions, the low two bits select the piece (0 = knight, 1 = bishop, 2 = rook, 3 = queen).

Helper methods: `of`, `from`, `to`, `flags`, `isCapture`, `isPromotion`, `isEnPassant`, `isDoublePush`, `isCastle`, `promotionType`, and `toUci` (for example `"e2e4"` or `"g7g8q"`).

### `Attacks`

Attack lookup for every piece type.

- **Knights, kings and pawns** use tables precomputed once in a static initializer (`KNIGHT[64]`, `KING[64]`, `PAWN[2][64]`). Each entry is the bitboard of squares attacked from that square, built by a shared `stepMask` helper that discards moves falling off the board.
- **Rooks, bishops and queens** depend on blocking pieces, so they are computed on demand by `slide`, which walks one direction from the square until it hits the edge or the first occupied square. The blocker square is *included*, because it may be a capturable enemy piece; the caller removes own-piece squares afterwards.
- `queen` is simply `rook | bishop`.

The ray-walking approach was chosen because it is simple and easy to verify. Magic bitboards are a possible later optimisation, and the public method signatures would not need to change.

### `MoveGenerator`

Two entry points, both filling a caller-provided `int[]` and returning how many moves they wrote. `MAX_MOVES = 256` is a safe upper bound for any chess position.

- **`generate(board, moves)`** produces **pseudo-legal** moves for the side to move.
- **`generateLegal(board, moves)`** calls `generate`, then for each move does `makeMove`, keeps it only if the mover's king is not attacked, and `unmakeMove`. The board is left unchanged when it returns.

Pseudo-legal logic by piece:

- **Knights, bishops, rooks, queens, king** (`pieceMoves`): for each piece, get its attack bitboard, remove squares occupied by own pieces, then emit one move per remaining square. `addTargets` flags the move as a capture if an enemy piece stands on the target.
- **Pawns** (`pawnMoves`): single pushes, double pushes from the start rank (only if both squares are empty), captures using the pawn attack table, **promotions** (four moves per promotion, with or without capture), and **en passant** when the board's en passant square is among the pawn's attacked squares.
- **Castling** (`castlingMoves`): a castling move is generated only when all of these hold:
  1. The relevant castling right is still set.
  2. The king is on its home square and **not currently in check**.
  3. The rook is on its home square.
  4. The squares between king and rook are empty.
  5. The squares the king passes through and lands on are **not attacked**.

### `Perft`

Performance test ("perft") counts every leaf position reachable in exactly *n* legal moves. Because the correct totals for well-known positions are published, matching them is strong evidence that move generation is right: a single mistake in castling, en passant, promotion or pin handling changes the total.

| Method | Purpose |
|---|---|
| `perft(board, depth)` | Returns the number of leaf nodes at the given depth |
| `divide(board, depth)` | Returns the node count under each legal root move. When a total is wrong, comparing this breakdown against a reference engine such as Stockfish (`go perft N`) pinpoints the faulty move |
| `main` | Benchmarks the start position for depths 1-6 and prints nodes per second |

Implementation notes:

- It generates pseudo-legal moves, makes each one, keeps it only if the mover's king is safe, recurses, then unmakes it.
- **No allocation during the search:** one move array per depth is created up front and reused.
- **Leaf shortcut:** at depth 1 it counts legal moves instead of recursing one level further.

**Measured results (start position):**

| Depth | Nodes | Matches reference |
|---|---|---|
| 1 | 20 | Yes |
| 2 | 400 | Yes |
| 3 | 8,902 | Yes |
| 4 | 197,281 | Yes |
| 5 | 4,865,609 | Yes |
| 6 | 119,060,324 (about 17 M nodes/s) | Yes |

---

## `com.neurochess.ui`

### `Launcher`

The program entry point. It only calls `NeuroChessApp.main`. This indirection exists because launching a class that directly extends `javafx.application.Application` from a plain classpath can fail with a "JavaFX runtime components are missing" error; a separate launcher class avoids it.

### `NeuroChessApp`

The JavaFX `Application`. It owns a real `Board` and plays human-vs-human games. The UI is a thin layer: **all chess rules come from `core`**, and the app never decides on its own whether a move is legal.

**Layout:** an 8x8 `GridPane` of `StackPane` cells on the left (square colour, highlight overlays, piece glyph, move hint, all stacked in that order), and a side panel on the right with the title, status text, mode label, Undo and New game buttons, and the move list.

**Game flow**

1. After every change, `refresh()` calls `MoveGenerator.generateLegal` and stores the legal moves for the side to move. Everything else in the UI is derived from that list.
2. `onSquareClicked(sq)`:
   - If a piece is already selected and the clicked square is a legal destination, the move is played. When several legal moves share the same from and to squares (a promotion has four), `choosePromotion` shows a dialog and picks the matching move.
   - Otherwise, if the clicked square holds a piece of the side to move that has at least one legal move, it becomes the selection. Anything else clears the selection.
3. `play(move)` calls `board.makeMove` and appends the move to a history list. `undo()` removes the last entry and calls `board.unmakeMove`, relying on the history stack inside `Board`. `newGame()` resets the board and clears the history.

**Visual feedback**

- The selected square is tinted yellow.
- Legal destinations show a dot (quiet moves) or a ring (captures).
- The last move's from and to squares are tinted.
- The king's square turns red when the side to move is in check.

**Game-end detection** is derived from the legal-move list: no legal moves means checkmate if the side to move is in check, otherwise stalemate. A halfmove clock of 100 or more shows a fifty-move draw. Clicks on the board are ignored once the game is over, but Undo still works.

**Known gaps (not yet implemented):** no board flipping or coordinate labels, no draw by repetition or insufficient material, and the move list shows coordinate notation like `e2e4` instead of standard notation like `e4`. There is no engine opponent yet, and the UI has no automated tests; its behaviour was verified by playing scripted checks (fool's mate, castling, en passant, undo).

---

## Tests (`src/test/java/com/neurochess/core`)

| Test class | What it verifies |
|---|---|
| `SquareTest` (4) | Corner indices, name/parse round trip for all 64 squares, file and rank extraction, rejection of invalid names |
| `BoardTest` (7) | Start-position piece counts and state, FEN round trip across four positions, rejection of malformed FEN |
| `MoveTest` (3) | Packing and unpacking of fields, promotion and capture flags, castling and en passant flags, UCI output |
| `AttacksTest` (7) | Knight, king and pawn patterns including edges, rook/bishop/queen counts on an empty board, blocker handling |
| `MoveGeneratorTest` (9) | 20 moves from the start position for both sides, promotions, en passant, both castles, castling blocked by attacked squares and by check, attack detection |
| `MakeUnmakeTest` (6) | Double push and en passant square, fullmove and halfmove counters, castling moves the rook and clears rights, en passant removes the captured pawn, promotion capture on a rook square removes the right, and a **make/unmake round trip over every move in five tricky positions** that must restore the exact original FEN |
| `LegalMoveTest` (5) | 20 legal moves at the start, a king in check must escape, a pinned knight cannot move, fool's mate is checkmate, a stalemate position has no moves and no check, and `generateLegal` leaves the board unchanged |
| `PerftTest` (26) | Node counts at several depths for the start position and five standard perft stress positions (Kiwipete, plus positions covering endgames, promotions and castling-right edge cases), all matching the published reference values and leaving the board unchanged |

---

## Roadmap (not yet implemented)

- [x] Chess core: bitboards, FEN, move generation, make/unmake, legal moves
- [x] Perft validation against published node counts
- [x] Connect the JavaFX board to the real `Board` (click-to-move, legal-move highlighting, undo, move list)
- [ ] Classic engine: material and piece-square evaluation, negamax, alpha-beta, iterative deepening, quiescence search, transposition table
- [ ] Human vs engine play and an evaluation bar in the UI
- [ ] Python training pipeline and CNN evaluator (PyTorch, Kaggle GPU)
- [ ] ONNX export and Java integration for NeuroChess Neural mode
- [ ] UI polish: board flipping, coordinate labels, standard move notation, repetition and insufficient-material draws
- [ ] Deferred: UCI protocol, PGN import/export, self-play experiments
