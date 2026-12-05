# NeuroChess

A chess engine and desktop app built from scratch in **Java 25** with a **JavaFX** interface. The long-term goal is two selectable engines that can be compared on identical positions:

- **NeuroChess Classic**: hand-written search (negamax, alpha-beta pruning) with a handcrafted evaluation.
- **NeuroChess Neural**: the same search driven by a CNN position evaluator trained in PyTorch and exported to ONNX.

This README documents what exists **today**. Planned work is listed separately at the bottom and is not implemented yet.

---

## Tech stack

| Area | Tool |
|---|---|
| Language | Java 25 (LTS) |
| UI | JavaFX 25 |
| Build | Maven |
| Tests | JUnit 5 |
| ML (planned) | PyTorch, ONNX, trained on Kaggle's free GPU |

## Current status

| Phase | Description | Status |
|---|---|---|
| 1-2 | Architecture decisions, environment setup | Done |
| 3 | JavaFX shell with a static board | Done |
| 4.1 | `Side`, `PieceType`, `Square` | Done |
| 4.2 | Bitboard `Board` with FEN load/save | Done |
| 4.3 | `Move` encoding and `Attacks` tables | Done |
| 4.4 | Pseudo-legal move generation | Done |
| 4.5 | Make/unmake move and legality filter | Next |
| 4.6 | Perft validation | Planned |

## Project structure

```
src/
├── main/java/com/neurochess/
│   ├── core/    Side, PieceType, Square, Board, Move, Attacks, MoveGenerator
│   └── ui/      Launcher, NeuroChessApp
└── test/java/com/neurochess/core/
                 SquareTest, BoardTest, MoveTest, AttacksTest, MoveGeneratorTest
```

The `core` package has no JavaFX dependency, so the chess logic can be tested and reused independently of the UI.

## Running the project

- **Run the app:** open the project in IntelliJ IDEA with JDK 25, let Maven finish importing, then run `Launcher.main()`.
- **Run the tests:** right-click the `src/test/java` folder and choose Run All Tests, or use the Maven tool window (`Lifecycle > test`).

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

A **pseudo-legal** move obeys how the piece moves but may leave the mover's own king in check. A **legal** move does not. The generator currently produces pseudo-legal moves; the legality filter is the next step (4.5).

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

Important methods:

| Method | Purpose |
|---|---|
| `startPosition()` | Returns the standard starting position |
| `fromFen(String)` | Parses a FEN string; validates ranks, piece letters, side to move, castling field and en passant square, and throws `IllegalArgumentException` on malformed input |
| `toFen()` | Serialises the position back to FEN. A FEN round trip returns the identical string, which the tests verify |
| `pieces(side, type)` | The bitboard for one piece type of one side |
| `occupancy(side)` / `occupancy()` | All squares occupied by one side / by both |
| `pieceCharAt(sq)` | `'P'`, `'n'`, etc. (uppercase = white), or `'.'` if empty |
| `isSquareAttacked(sq, by)` | Whether side `by` attacks `sq` (see below) |
| `kingSquare(side)` | The king's square, found with `numberOfTrailingZeros` |
| `toString()` | ASCII board for debugging |

**How `isSquareAttacked` works.** Instead of generating every enemy move, it works backwards from the target square:

1. A pawn pattern from `sq` using the *opposite* side's pawn direction, intersected with the attacker's pawns. If they overlap, a pawn attacks `sq`.
2. Knight and king patterns from `sq`, intersected with the attacker's knights and king.
3. Bishop-style rays from `sq` (stopping at blockers), intersected with the attacker's bishops and queens.
4. Rook-style rays from `sq`, intersected with the attacker's rooks and queens.

If any intersection is non-empty, the square is attacked. This is used for castling checks now and will be used for legality checks next.

*Current limitation:* `Board` can be loaded from FEN and queried, but it cannot yet apply moves. Make/unmake is step 4.5.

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

`generate(Board board, int[] moves)` fills a caller-provided array with every pseudo-legal move for the side to move and returns how many it wrote. `MAX_MOVES = 256` is a safe upper bound for any chess position.

Logic by piece:

- **Knights, bishops, rooks, queens, king** (`pieceMoves`): for each piece, get its attack bitboard, remove squares occupied by own pieces, then emit one move per remaining square. `addTargets` flags the move as a capture if an enemy piece stands on the target.
- **Pawns** (`pawnMoves`): handles single pushes, double pushes from the start rank (only if both squares are empty), captures using the pawn attack table, **promotions** (four moves per promotion, with or without capture), and **en passant** when the board's en passant square is among the pawn's attacked squares.
- **Castling** (`castlingMoves`): a castling move is generated only when all of these hold:
  1. The relevant castling right is still set.
  2. The king is on its home square and **not currently in check**.
  3. The rook is on its home square.
  4. The squares between king and rook are empty.
  5. The squares the king passes through and lands on are **not attacked**.

---

## `com.neurochess.ui`

### `Launcher`

The program entry point. It only calls `NeuroChessApp.main`. This indirection exists because launching a class that directly extends `javafx.application.Application` from a plain classpath can fail with a "JavaFX runtime components are missing" error; a separate launcher class avoids it.

### `NeuroChessApp`

The JavaFX `Application`. It builds the window: an 8x8 `GridPane` where each cell is a `StackPane` containing a coloured `Rectangle` (light `#f0d9b5`, dark `#b58863`) and, where applicable, a `Text` node with the Unicode chess glyph for the piece. A status label sits below the board.

*Current limitation:* the pieces shown come from a hard-coded display array, not from `Board`. Connecting the UI to the real `Board`, click handling and legal-move highlighting is planned after the move generator is finished.

---

## Tests (`src/test/java/com/neurochess/core`)

| Test class | What it verifies |
|---|---|
| `SquareTest` (4) | Corner indices, name/parse round trip for all 64 squares, file and rank extraction, rejection of invalid names |
| `BoardTest` (7) | Start-position piece counts and state, FEN round trip across four positions, rejection of malformed FEN |
| `MoveTest` (3) | Packing and unpacking of fields, promotion and capture flags, castling and en passant flags, UCI output |
| `AttacksTest` (7) | Knight, king and pawn patterns including edges, rook/bishop/queen counts on an empty board, blocker handling |
| `MoveGeneratorTest` (9) | 20 moves from the start position for both sides, promotions, en passant, both castles, castling blocked by attacked squares and by check, attack detection |

---

## Roadmap (not yet implemented)

- [ ] **4.5** Make/unmake move and legal-move filtering
- [ ] **4.6** Perft tests against known node counts to prove move generation is correct
- [ ] Connect the JavaFX board to the real `Board` (click-to-move, legal-move highlighting, undo, move list)
- [ ] Classic engine: negamax, alpha-beta, iterative deepening, quiescence search, transposition table
- [ ] Evaluation bar in the UI
- [ ] Python training pipeline and CNN evaluator (PyTorch, Kaggle GPU)
- [ ] ONNX export and Java integration for NeuroChess Neural mode
- [ ] Deferred: UCI protocol, PGN import/export, self-play experiments
