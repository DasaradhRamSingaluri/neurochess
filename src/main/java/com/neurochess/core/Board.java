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