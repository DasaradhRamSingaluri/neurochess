package com.neurochess.core;

import java.util.LinkedHashMap;
import java.util.Map;

public final class Perft {
    private Perft() {}

    /** Counts leaf positions reachable in exactly `depth` legal moves. */
    public static long perft(Board board, int depth) {
        if (depth < 0) throw new IllegalArgumentException("depth must be >= 0");
        return perft(board, depth, new int[depth + 1][MoveGenerator.MAX_MOVES]);
    }

    private static long perft(Board board, int depth, int[][] buffers) {
        if (depth == 0) return 1;
        int[] moves = buffers[depth];
        int count = MoveGenerator.generate(board, moves);
        Side us = board.sideToMove();
        long nodes = 0;
        for (int i = 0; i < count; i++) {
            board.makeMove(moves[i]);
            if (!board.isInCheck(us)) {
                nodes += depth == 1 ? 1 : perft(board, depth - 1, buffers);
            }
            board.unmakeMove(moves[i]);
        }
        return nodes;
    }

    /** Node count under each legal root move. Compare with Stockfish's "go perft N" to find bugs. */
    public static Map<String, Long> divide(Board board, int depth) {
        Map<String, Long> result = new LinkedHashMap<>();
        int[] moves = new int[MoveGenerator.MAX_MOVES];
        int count = MoveGenerator.generate(board, moves);
        Side us = board.sideToMove();
        for (int i = 0; i < count; i++) {
            board.makeMove(moves[i]);
            if (!board.isInCheck(us)) {
                result.put(Move.toUci(moves[i]), depth <= 1 ? 1L : perft(board, depth - 1));
            }
            board.unmakeMove(moves[i]);
        }
        return result;
    }

    /** Quick speed check: run it from IntelliJ's green arrow next to main. */
    public static void main(String[] args) {
        Board board = Board.startPosition();
        for (int depth = 1; depth <= 6; depth++) {
            long start = System.nanoTime();
            long nodes = perft(board, depth);
            double seconds = (System.nanoTime() - start) / 1e9;
            System.out.printf("depth %d: %,d nodes in %.2fs (%.1f M nodes/s)%n",
                    depth, nodes, seconds, nodes / seconds / 1e6);
        }
    }
}