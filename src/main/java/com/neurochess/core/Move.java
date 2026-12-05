package com.neurochess.core;

public final class Move {
    private Move() {}

    public static final int QUIET = 0;
    public static final int DOUBLE_PUSH = 1;
    public static final int KING_CASTLE = 2;
    public static final int QUEEN_CASTLE = 3;
    public static final int CAPTURE = 4;
    public static final int EN_PASSANT = 5;
    public static final int PROMO_KNIGHT = 8;
    public static final int PROMO_BISHOP = 9;
    public static final int PROMO_ROOK = 10;
    public static final int PROMO_QUEEN = 11;
    public static final int PROMO_KNIGHT_CAPTURE = 12;
    public static final int PROMO_BISHOP_CAPTURE = 13;
    public static final int PROMO_ROOK_CAPTURE = 14;
    public static final int PROMO_QUEEN_CAPTURE = 15;

    public static int of(int from, int to, int flags) {
        return from | (to << 6) | (flags << 12);
    }

    public static int from(int move) { return move & 63; }
    public static int to(int move) { return (move >> 6) & 63; }
    public static int flags(int move) { return (move >> 12) & 15; }

    public static boolean isCapture(int move) { return (flags(move) & 4) != 0; }
    public static boolean isPromotion(int move) { return (flags(move) & 8) != 0; }
    public static boolean isEnPassant(int move) { return flags(move) == EN_PASSANT; }
    public static boolean isDoublePush(int move) { return flags(move) == DOUBLE_PUSH; }
    public static boolean isCastle(int move) {
        int f = flags(move);
        return f == KING_CASTLE || f == QUEEN_CASTLE;
    }

    /** Only valid when isPromotion(move) is true. */
    public static PieceType promotionType(int move) {
        return PieceType.values()[1 + (flags(move) & 3)];
    }

    public static String toUci(int move) {
        String s = Square.name(from(move)) + Square.name(to(move));
        if (isPromotion(move)) s += "nbrq".charAt(flags(move) & 3);
        return s;
    }
}