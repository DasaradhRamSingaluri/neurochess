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
    private int ply;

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

    public void makeMove(int move) {
        Side us = sideToMove;
        Side them = us.opposite();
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

        if (flags == Move.EN_PASSANT) {
            int capSq = us == Side.WHITE ? to - 8 : to + 8;
            captured = PieceType.PAWN.ordinal();
            pieces[them.ordinal()][captured] &= ~(1L << capSq);
        } else if (Move.isCapture(move)) {
            captured = pieceTypeAt(them, to);
            pieces[them.ordinal()][captured] &= ~toBit;
        }
        histCaptured[ply] = captured;
        ply++;

        long[] mine = pieces[us.ordinal()];
        mine[moved] &= ~fromBit;
        int placed = Move.isPromotion(move) ? Move.promotionType(move).ordinal() : moved;
        mine[placed] |= toBit;

        if (flags == Move.KING_CASTLE) {
            moveRook(mine, us, 7, 5);
        } else if (flags == Move.QUEEN_CASTLE) {
            moveRook(mine, us, 0, 3);
        }

        castlingRights &= CASTLING_MASK[from] & CASTLING_MASK[to];
        enPassantSquare = flags == Move.DOUBLE_PUSH ? (from + to) / 2 : Square.NONE;
        halfmoveClock = (moved == PieceType.PAWN.ordinal() || captured >= 0) ? 0 : halfmoveClock + 1;
        if (us == Side.BLACK) fullmoveNumber++;
        sideToMove = them;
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