package com.neurochess.core;

public final class Board {
    public static final String START_FEN =
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";

    public static final int WHITE_KINGSIDE = 1;
    public static final int WHITE_QUEENSIDE = 2;
    public static final int BLACK_KINGSIDE = 4;
    public static final int BLACK_QUEENSIDE = 8;

    private static final String PIECE_CHARS = "pnbrqk";

    private final long[][] pieces = new long[2][PieceType.COUNT];
    private Side sideToMove = Side.WHITE;
    private int castlingRights;
    private int enPassantSquare = Square.NONE;
    private int halfmoveClock;
    private int fullmoveNumber = 1;

    private static final int MAX_PLY = 1024;

    // Undo history: one slot per move made.
    private final int[] histCaptured = new int[MAX_PLY];
    private final int[] histCastling = new int[MAX_PLY];
    private final int[] histEnPassant = new int[MAX_PLY];
    private final int[] histHalfmove = new int[MAX_PLY];
    private final long[] histHash = new long[MAX_PLY];
    private int ply;

    private long hash;

    // Zobrist keys: fixed seed, so hashes are reproducible between runs.
    private static final long[][][] ZOBRIST_PIECE = new long[2][PieceType.COUNT][64];
    private static final long[] ZOBRIST_CASTLING = new long[16];
    private static final long[] ZOBRIST_EP_FILE = new long[8];
    private static final long ZOBRIST_SIDE;
    static {
        java.util.SplittableRandom random = new java.util.SplittableRandom(0x4E657572_6F436865L);
        for (int side = 0; side < 2; side++) {
            for (int type = 0; type < PieceType.COUNT; type++) {
                for (int sq = 0; sq < 64; sq++) {
                    ZOBRIST_PIECE[side][type][sq] = random.nextLong();
                }
            }
        }
        for (int i = 0; i < 16; i++) ZOBRIST_CASTLING[i] = random.nextLong();
        for (int i = 0; i < 8; i++) ZOBRIST_EP_FILE[i] = random.nextLong();
        ZOBRIST_SIDE = random.nextLong();
    }

    /** Castling rights that survive a move from or to each square. */
    private static final int[] CASTLING_MASK = new int[64];
    static {
        for (int i = 0; i < 64; i++) CASTLING_MASK[i] = 15;
        CASTLING_MASK[0] = 15 & ~WHITE_QUEENSIDE;                      // a1
        CASTLING_MASK[7] = 15 & ~WHITE_KINGSIDE;                       // h1
        CASTLING_MASK[4] = 15 & ~(WHITE_KINGSIDE | WHITE_QUEENSIDE);   // e1
        CASTLING_MASK[56] = 15 & ~BLACK_QUEENSIDE;                     // a8
        CASTLING_MASK[63] = 15 & ~BLACK_KINGSIDE;                      // h8
        CASTLING_MASK[60] = 15 & ~(BLACK_KINGSIDE | BLACK_QUEENSIDE);  // e8
    }

    private Board() {}

    public static Board startPosition() {
        return fromFen(START_FEN);
    }

    public static Board fromFen(String fen) {
        if (fen == null) throw new IllegalArgumentException("FEN is null");
        String[] parts = fen.trim().split("\\s+");
        if (parts.length < 4) throw new IllegalArgumentException("Bad FEN: " + fen);

        Board b = new Board();

        String[] ranks = parts[0].split("/");
        if (ranks.length != 8) throw new IllegalArgumentException("Bad FEN ranks: " + fen);
        for (int i = 0; i < 8; i++) {
            int rank = 7 - i;
            int file = 0;
            for (char c : ranks[i].toCharArray()) {
                if (c >= '1' && c <= '8') {
                    file += c - '0';
                } else {
                    if (file > 7) throw new IllegalArgumentException("Bad FEN rank: " + ranks[i]);
                    Side side = Character.isUpperCase(c) ? Side.WHITE : Side.BLACK;
                    int type = PIECE_CHARS.indexOf(Character.toLowerCase(c));
                    if (type < 0) throw new IllegalArgumentException("Bad FEN piece: " + c);
                    b.pieces[side.ordinal()][type] |= 1L << Square.of(file, rank);
                    file++;
                }
            }
            if (file != 8) throw new IllegalArgumentException("Bad FEN rank: " + ranks[i]);
        }

        switch (parts[1]) {
            case "w" -> b.sideToMove = Side.WHITE;
            case "b" -> b.sideToMove = Side.BLACK;
            default -> throw new IllegalArgumentException("Bad FEN side: " + parts[1]);
        }

        if (!parts[2].equals("-")) {
            for (char c : parts[2].toCharArray()) {
                switch (c) {
                    case 'K' -> b.castlingRights |= WHITE_KINGSIDE;
                    case 'Q' -> b.castlingRights |= WHITE_QUEENSIDE;
                    case 'k' -> b.castlingRights |= BLACK_KINGSIDE;
                    case 'q' -> b.castlingRights |= BLACK_QUEENSIDE;
                    default -> throw new IllegalArgumentException("Bad FEN castling: " + parts[2]);
                }
            }
        }

        b.enPassantSquare = parts[3].equals("-") ? Square.NONE : Square.parse(parts[3]);
        if (parts.length > 4) b.halfmoveClock = Integer.parseInt(parts[4]);
        if (parts.length > 5) b.fullmoveNumber = Integer.parseInt(parts[5]);
        b.hash = b.computeHash();
        return b;
    }

    public String toFen() {
        StringBuilder sb = new StringBuilder();
        for (int rank = 7; rank >= 0; rank--) {
            int empty = 0;
            for (int file = 0; file < 8; file++) {
                char c = pieceCharAt(Square.of(file, rank));
                if (c == '.') {
                    empty++;
                } else {
                    if (empty > 0) { sb.append(empty); empty = 0; }
                    sb.append(c);
                }
            }
            if (empty > 0) sb.append(empty);
            if (rank > 0) sb.append('/');
        }
        sb.append(sideToMove == Side.WHITE ? " w " : " b ");
        if (castlingRights == 0) {
            sb.append('-');
        } else {
            if ((castlingRights & WHITE_KINGSIDE) != 0) sb.append('K');
            if ((castlingRights & WHITE_QUEENSIDE) != 0) sb.append('Q');
            if ((castlingRights & BLACK_KINGSIDE) != 0) sb.append('k');
            if ((castlingRights & BLACK_QUEENSIDE) != 0) sb.append('q');
        }
        sb.append(' ');
        sb.append(enPassantSquare == Square.NONE ? "-" : Square.name(enPassantSquare));
        sb.append(' ').append(halfmoveClock).append(' ').append(fullmoveNumber);
        return sb.toString();
    }

    public long pieces(Side side, PieceType type) {
        return pieces[side.ordinal()][type.ordinal()];
    }

    public long occupancy(Side side) {
        long occ = 0L;
        for (long bb : pieces[side.ordinal()]) occ |= bb;
        return occ;
    }

    public long occupancy() {
        return occupancy(Side.WHITE) | occupancy(Side.BLACK);
    }

    /** Returns 'P','n', etc. (uppercase = white), or '.' for an empty square. */
    public char pieceCharAt(int sq) {
        long mask = 1L << sq;
        for (Side side : Side.values()) {
            for (int type = 0; type < PieceType.COUNT; type++) {
                if ((pieces[side.ordinal()][type] & mask) != 0) {
                    char c = PIECE_CHARS.charAt(type);
                    return side == Side.WHITE ? Character.toUpperCase(c) : c;
                }
            }
        }
        return '.';
    }

    public Side sideToMove() { return sideToMove; }
    public int castlingRights() { return castlingRights; }
    public int enPassantSquare() { return enPassantSquare; }
    public int halfmoveClock() { return halfmoveClock; }
    public int fullmoveNumber() { return fullmoveNumber; }

    /** 64-bit fingerprint of the position (pieces, castling rights, en passant file, side to move). */
    public long hash() {
        return hash;
    }

    /** Zobrist key for the en passant file, but only if the side to move has a pawn that can capture there. */
    private long epKey() {
        if (enPassantSquare == Square.NONE) return 0L;
        Side stm = sideToMove;
        if ((Attacks.pawn(stm.opposite(), enPassantSquare) & pieces(stm, PieceType.PAWN)) == 0) return 0L;
        return ZOBRIST_EP_FILE[Square.file(enPassantSquare)];
    }

    /** Computes the hash from scratch. Used when loading a FEN; make/unmake update it incrementally. */
    private long computeHash() {
        long h = 0L;
        for (int side = 0; side < 2; side++) {
            for (int type = 0; type < PieceType.COUNT; type++) {
                long bb = pieces[side][type];
                while (bb != 0) {
                    int sq = Long.numberOfTrailingZeros(bb);
                    bb &= bb - 1;
                    h ^= ZOBRIST_PIECE[side][type][sq];
                }
            }
        }
        h ^= ZOBRIST_CASTLING[castlingRights];
        h ^= epKey();
        if (sideToMove == Side.BLACK) h ^= ZOBRIST_SIDE;
        return h;
    }

    private void hashRook(Side us, int fromFile, int toFile) {
        int base = us == Side.WHITE ? 0 : 56;
        long[] keys = ZOBRIST_PIECE[us.ordinal()][PieceType.ROOK.ordinal()];
        hash ^= keys[base + fromFile] ^ keys[base + toFile];
    }

    /** Light/dark square masks: a1 is a dark square, so dark squares are those with file + rank even. */
    private static final long DARK_SQUARES = 0xAA55AA55AA55AA55L;

    /**
     * How many times the current position (same side to move) occurred earlier since the last
     * pawn move or capture. Only positions reached by moves made on this board are known.
     */
    public int repetitionCount() {
        int count = 0;
        int limit = Math.min(halfmoveClock, ply);
        for (int back = 4; back <= limit; back += 2) {   // a repeat needs at least 4 plies
            if (histHash[ply - back] == hash) count++;
        }
        return count;
    }

    /** True as soon as the current position has occurred at least once before (fast check for search). */
    public boolean isRepetition() {
        int limit = Math.min(halfmoveClock, ply);
        for (int back = 4; back <= limit; back += 2) {
            if (histHash[ply - back] == hash) return true;
        }
        return false;
    }

    /**
     * Dead positions: K vs K, K+minor vs K, and bishops only with all bishops on the same colour.
     * Positions with more than four pieces are never treated as dead.
     */
    public boolean isInsufficientMaterial() {
        if (Long.bitCount(occupancy()) > 4) return false;
        long knights = 0L;
        long bishops = 0L;
        for (Side side : Side.values()) {
            if (pieces(side, PieceType.PAWN) != 0
                    || pieces(side, PieceType.ROOK) != 0
                    || pieces(side, PieceType.QUEEN) != 0) {
                return false;
            }
            knights |= pieces(side, PieceType.KNIGHT);
            bishops |= pieces(side, PieceType.BISHOP);
        }
        int minors = Long.bitCount(knights) + Long.bitCount(bishops);
        if (minors <= 1) return true;
        if (knights == 0) {
            return (bishops & DARK_SQUARES) == 0 || (bishops & ~DARK_SQUARES) == 0;
        }
        return false;
    }

    /** Returns whether the side has pawns, major pieces, or at least two minor pieces to mate. */
    public boolean hasMatingMaterial(Side side) {
        if (pieces(side, PieceType.PAWN) != 0
                || pieces(side, PieceType.ROOK) != 0
                || pieces(side, PieceType.QUEEN) != 0) {
            return true;
        }
        int minors = Long.bitCount(pieces(side, PieceType.KNIGHT) | pieces(side, PieceType.BISHOP));
        return minors >= 2;
    }

    /** True if any piece of side `by` attacks square `sq` on the current board. */
    public boolean isSquareAttacked(int sq, Side by) {
        long occ = occupancy();
        if ((Attacks.pawn(by.opposite(), sq) & pieces(by, PieceType.PAWN)) != 0) return true;
        if ((Attacks.knight(sq) & pieces(by, PieceType.KNIGHT)) != 0) return true;
        if ((Attacks.king(sq) & pieces(by, PieceType.KING)) != 0) return true;
        long bishopsQueens = pieces(by, PieceType.BISHOP) | pieces(by, PieceType.QUEEN);
        if ((Attacks.bishop(sq, occ) & bishopsQueens) != 0) return true;
        long rooksQueens = pieces(by, PieceType.ROOK) | pieces(by, PieceType.QUEEN);
        return (Attacks.rook(sq, occ) & rooksQueens) != 0;
    }

    public int kingSquare(Side side) {
        return Long.numberOfTrailingZeros(pieces(side, PieceType.KING));
    }

    /** Piece type index on `sq` for either side, or -1 if the square is empty. */
    public int pieceTypeAt(int sq) {
        int white = pieceTypeAt(Side.WHITE, sq);
        return white >= 0 ? white : pieceTypeAt(Side.BLACK, sq);
    }

    /** Index of the piece type of `side` standing on `sq`, or -1 if none. */
    private int pieceTypeAt(Side side, int sq) {
        long mask = 1L << sq;
        long[] bbs = pieces[side.ordinal()];
        for (int type = 0; type < PieceType.COUNT; type++) {
            if ((bbs[type] & mask) != 0) return type;
        }
        return -1;
    }

    private static void moveRook(long[] mine, Side us, int fromFile, int toFile) {
        int base = us == Side.WHITE ? 0 : 56;
        int rook = PieceType.ROOK.ordinal();
        mine[rook] &= ~(1L << (base + fromFile));
        mine[rook] |= 1L << (base + toFile);
    }

    public boolean isInCheck(Side side) {
        long king = pieces(side, PieceType.KING);
        if (king == 0) return false;
        return isSquareAttacked(Long.numberOfTrailingZeros(king), side.opposite());
    }

    /** Passes the turn without moving (used by null-move pruning). Undo with unmakeNullMove(). */
    public void makeNullMove() {
        histCastling[ply] = castlingRights;
        histEnPassant[ply] = enPassantSquare;
        histHalfmove[ply] = halfmoveClock;
        histHash[ply] = hash;
        ply++;

        hash ^= epKey();                 // remove the en passant contribution of the old side to move
        enPassantSquare = Square.NONE;
        sideToMove = sideToMove.opposite();
        hash ^= ZOBRIST_SIDE;
    }

    public void unmakeNullMove() {
        ply--;
        sideToMove = sideToMove.opposite();
        castlingRights = histCastling[ply];
        enPassantSquare = histEnPassant[ply];
        halfmoveClock = histHalfmove[ply];
        hash = histHash[ply];
    }


    public void makeMove(int move) {
        Side us = sideToMove;
        Side them = us.opposite();
        int u = us.ordinal();
        int t = them.ordinal();
        int from = Move.from(move);
        int to = Move.to(move);
        int flags = Move.flags(move);
        long fromBit = 1L << from;
        long toBit = 1L << to;

        int moved = pieceTypeAt(us, from);
        int captured = -1;

        histCastling[ply] = castlingRights;
        histEnPassant[ply] = enPassantSquare;
        histHalfmove[ply] = halfmoveClock;
        histHash[ply] = hash;

        hash ^= epKey();   // remove the old en passant contribution (computed on the old position)

        if (flags == Move.EN_PASSANT) {
            int capSq = us == Side.WHITE ? to - 8 : to + 8;
            captured = PieceType.PAWN.ordinal();
            pieces[t][captured] &= ~(1L << capSq);
            hash ^= ZOBRIST_PIECE[t][captured][capSq];
        } else if (Move.isCapture(move)) {
            captured = pieceTypeAt(them, to);
            pieces[t][captured] &= ~toBit;
            hash ^= ZOBRIST_PIECE[t][captured][to];
        }
        histCaptured[ply] = captured;
        ply++;

        long[] mine = pieces[u];
        mine[moved] &= ~fromBit;
        int placed = Move.isPromotion(move) ? Move.promotionType(move).ordinal() : moved;
        mine[placed] |= toBit;
        hash ^= ZOBRIST_PIECE[u][moved][from] ^ ZOBRIST_PIECE[u][placed][to];

        if (flags == Move.KING_CASTLE) {
            moveRook(mine, us, 7, 5);
            hashRook(us, 7, 5);
        } else if (flags == Move.QUEEN_CASTLE) {
            moveRook(mine, us, 0, 3);
            hashRook(us, 0, 3);
        }

        int oldRights = castlingRights;
        castlingRights &= CASTLING_MASK[from] & CASTLING_MASK[to];
        hash ^= ZOBRIST_CASTLING[oldRights] ^ ZOBRIST_CASTLING[castlingRights];

        enPassantSquare = flags == Move.DOUBLE_PUSH ? (from + to) / 2 : Square.NONE;

        halfmoveClock = (moved == PieceType.PAWN.ordinal() || captured >= 0) ? 0 : halfmoveClock + 1;
        if (us == Side.BLACK) fullmoveNumber++;
        sideToMove = them;
        hash ^= ZOBRIST_SIDE;
        hash ^= epKey();   // add the new contribution (the new side to move may be able to capture)
    }

    public void unmakeMove(int move) {
        ply--;
        Side them = sideToMove;
        Side us = them.opposite();
        sideToMove = us;

        int from = Move.from(move);
        int to = Move.to(move);
        int flags = Move.flags(move);

        castlingRights = histCastling[ply];
        enPassantSquare = histEnPassant[ply];
        halfmoveClock = histHalfmove[ply];
        hash = histHash[ply];
        if (us == Side.BLACK) fullmoveNumber--;

        long[] mine = pieces[us.ordinal()];
        int onTo = pieceTypeAt(us, to);   // the piece now on `to` (the promoted piece, if any)
        mine[onTo] &= ~(1L << to);
        int original = Move.isPromotion(move) ? PieceType.PAWN.ordinal() : onTo;
        mine[original] |= 1L << from;

        if (flags == Move.KING_CASTLE) {
            moveRook(mine, us, 5, 7);
        } else if (flags == Move.QUEEN_CASTLE) {
            moveRook(mine, us, 3, 0);
        }

        int captured = histCaptured[ply];
        if (captured >= 0) {
            int capSq = flags == Move.EN_PASSANT ? (us == Side.WHITE ? to - 8 : to + 8) : to;
            pieces[them.ordinal()][captured] |= 1L << capSq;
        }
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        for (int rank = 7; rank >= 0; rank--) {
            sb.append(rank + 1).append("  ");
            for (int file = 0; file < 8; file++) {
                sb.append(pieceCharAt(Square.of(file, rank))).append(' ');
            }
            sb.append('\n');
        }
        sb.append("   a b c d e f g h");
        return sb.toString();
    }
}