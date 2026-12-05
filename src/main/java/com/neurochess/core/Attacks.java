package com.neurochess.core;

public final class Attacks {
    private Attacks() {}

    private static final long[] KNIGHT = new long[64];
    private static final long[] KING = new long[64];
    private static final long[][] PAWN = new long[2][64];

    private static final int[][] KNIGHT_STEPS =
            {{1, 2}, {2, 1}, {2, -1}, {1, -2}, {-1, -2}, {-2, -1}, {-2, 1}, {-1, 2}};
    private static final int[][] KING_STEPS =
            {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};

    static {
        for (int sq = 0; sq < 64; sq++) {
            int file = Square.file(sq);
            int rank = Square.rank(sq);
            KNIGHT[sq] = stepMask(file, rank, KNIGHT_STEPS);
            KING[sq] = stepMask(file, rank, KING_STEPS);
            PAWN[Side.WHITE.ordinal()][sq] = stepMask(file, rank, new int[][]{{-1, 1}, {1, 1}});
            PAWN[Side.BLACK.ordinal()][sq] = stepMask(file, rank, new int[][]{{-1, -1}, {1, -1}});
        }
    }

    private static long stepMask(int file, int rank, int[][] steps) {
        long mask = 0L;
        for (int[] step : steps) {
            int f = file + step[0];
            int r = rank + step[1];
            if (f >= 0 && f < 8 && r >= 0 && r < 8) {
                mask |= 1L << Square.of(f, r);
            }
        }
        return mask;
    }

    public static long knight(int sq) { return KNIGHT[sq]; }
    public static long king(int sq) { return KING[sq]; }

    /** Squares attacked by a pawn of the given side standing on sq. */
    public static long pawn(Side side, int sq) { return PAWN[side.ordinal()][sq]; }

    public static long rook(int sq, long occupancy) {
        return slide(sq, occupancy, 1, 0) | slide(sq, occupancy, -1, 0)
                | slide(sq, occupancy, 0, 1) | slide(sq, occupancy, 0, -1);
    }

    public static long bishop(int sq, long occupancy) {
        return slide(sq, occupancy, 1, 1) | slide(sq, occupancy, 1, -1)
                | slide(sq, occupancy, -1, 1) | slide(sq, occupancy, -1, -1);
    }

    public static long queen(int sq, long occupancy) {
        return rook(sq, occupancy) | bishop(sq, occupancy);
    }

    /** Walks one direction until the edge or the first blocker (the blocker square is included). */
    private static long slide(int sq, long occupancy, int df, int dr) {
        long attacks = 0L;
        int f = Square.file(sq) + df;
        int r = Square.rank(sq) + dr;
        while (f >= 0 && f < 8 && r >= 0 && r < 8) {
            long bit = 1L << Square.of(f, r);
            attacks |= bit;
            if ((occupancy & bit) != 0) break;
            f += df;
            r += dr;
        }
        return attacks;
    }
}