package com.neurochess.engine;

import com.neurochess.core.Board;
import com.neurochess.core.PieceType;
import com.neurochess.core.Side;

/** Static evaluation in centipawns, from the point of view of the side to move. */
public final class HandcraftedEvaluator implements Evaluator {
    private static final PieceType[] TYPES = PieceType.values();
    private static final int KING = PieceType.KING.ordinal();

    // Pawn, knight, bishop, rook, queen, king (king is not counted as material).
    private static final int[] VALUE = {100, 320, 330, 500, 900, 0};

    // Combined non-pawn material (both sides) at or below this counts as an endgame.
    private static final int ENDGAME_MATERIAL = 2600;

    // Piece-square tables, written from White's point of view with rank 8 on the top row.
    private static final int[] PAWN = {
            0,   0,   0,   0,   0,   0,   0,   0,
            50,  50,  50,  50,  50,  50,  50,  50,
            10,  10,  20,  30,  30,  20,  10,  10,
            5,   5,  10,  25,  25,  10,   5,   5,
            0,   0,   0,  20,  20,   0,   0,   0,
            5,  -5, -10,   0,   0, -10,  -5,   5,
            5,  10,  10, -20, -20,  10,  10,   5,
            0,   0,   0,   0,   0,   0,   0,   0
    };
    private static final int[] KNIGHT = {
            -50, -40, -30, -30, -30, -30, -40, -50,
            -40, -20,   0,   0,   0,   0, -20, -40,
            -30,   0,  10,  15,  15,  10,   0, -30,
            -30,   5,  15,  20,  20,  15,   5, -30,
            -30,   0,  15,  20,  20,  15,   0, -30,
            -30,   5,  10,  15,  15,  10,   5, -30,
            -40, -20,   0,   5,   5,   0, -20, -40,
            -50, -40, -30, -30, -30, -30, -40, -50
    };
    private static final int[] BISHOP = {
            -20, -10, -10, -10, -10, -10, -10, -20,
            -10,   0,   0,   0,   0,   0,   0, -10,
            -10,   0,   5,  10,  10,   5,   0, -10,
            -10,   5,   5,  10,  10,   5,   5, -10,
            -10,   0,  10,  10,  10,  10,   0, -10,
            -10,  10,  10,  10,  10,  10,  10, -10,
            -10,   5,   0,   0,   0,   0,   5, -10,
            -20, -10, -10, -10, -10, -10, -10, -20
    };
    private static final int[] ROOK = {
            0,   0,   0,   0,   0,   0,   0,   0,
            5,  10,  10,  10,  10,  10,  10,   5,
            -5,   0,   0,   0,   0,   0,   0,  -5,
            -5,   0,   0,   0,   0,   0,   0,  -5,
            -5,   0,   0,   0,   0,   0,   0,  -5,
            -5,   0,   0,   0,   0,   0,   0,  -5,
            -5,   0,   0,   0,   0,   0,   0,  -5,
            0,   0,   0,   5,   5,   0,   0,   0
    };
    private static final int[] QUEEN = {
            -20, -10, -10,  -5,  -5, -10, -10, -20,
            -10,   0,   0,   0,   0,   0,   0, -10,
            -10,   0,   5,   5,   5,   5,   0, -10,
            -5,   0,   5,   5,   5,   5,   0,  -5,
            0,   0,   5,   5,   5,   5,   0,  -5,
            -10,   5,   5,   5,   5,   5,   0, -10,
            -10,   0,   5,   0,   0,   0,   0, -10,
            -20, -10, -10,  -5,  -5, -10, -10, -20
    };
    private static final int[] KING_MIDDLE = {
            -30, -40, -40, -50, -50, -40, -40, -30,
            -30, -40, -40, -50, -50, -40, -40, -30,
            -30, -40, -40, -50, -50, -40, -40, -30,
            -30, -40, -40, -50, -50, -40, -40, -30,
            -20, -30, -30, -40, -40, -30, -30, -20,
            -10, -20, -20, -20, -20, -20, -20, -10,
            20,  20,   0,   0,   0,   0,  20,  20,
            20,  30,  10,   0,   0,  10,  30,  20
    };
    private static final int[] KING_END = {
            -50, -40, -30, -20, -20, -30, -40, -50,
            -30, -20, -10,   0,   0, -10, -20, -30,
            -30, -10,  20,  30,  30,  20, -10, -30,
            -30, -10,  30,  40,  40,  30, -10, -30,
            -30, -10,  30,  40,  40,  30, -10, -30,
            -30, -10,  20,  30,  30,  20, -10, -30,
            -30, -30,   0,   0,   0,   0, -30, -30,
            -50, -30, -30, -30, -30, -30, -30, -50
    };
    private static final int[][] TABLES = {PAWN, KNIGHT, BISHOP, ROOK, QUEEN, KING_MIDDLE};

    /** Score relative to the side to move: positive means the side to move is better. */
    @Override
    public int evaluate(Board board) {
        boolean endgame = nonPawnMaterial(board) <= ENDGAME_MATERIAL;
        int score = sideScore(board, Side.WHITE, endgame) - sideScore(board, Side.BLACK, endgame);
        return board.sideToMove() == Side.WHITE ? score : -score;
    }

    private static int nonPawnMaterial(Board board) {
        int total = 0;
        for (Side side : Side.values()) {
            for (int t = PieceType.KNIGHT.ordinal(); t <= PieceType.QUEEN.ordinal(); t++) {
                total += Long.bitCount(board.pieces(side, TYPES[t])) * VALUE[t];
            }
        }
        return total;
    }

    private static int sideScore(Board board, Side side, boolean endgame) {
        int score = 0;
        for (int t = 0; t < PieceType.COUNT; t++) {
            int[] table = (t == KING && endgame) ? KING_END : TABLES[t];
            long bb = board.pieces(side, TYPES[t]);
            while (bb != 0) {
                int sq = Long.numberOfTrailingZeros(bb);
                bb &= bb - 1;
                // Tables list rank 8 first. For White, square a1 (0) maps to row 7; Black uses the mirror.
                int index = side == Side.WHITE ? sq ^ 56 : sq;
                score += VALUE[t] + table[index];
            }
        }
        return score;
    }
}