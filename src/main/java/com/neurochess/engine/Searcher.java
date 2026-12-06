package com.neurochess.engine;

import com.neurochess.core.Board;
import com.neurochess.core.Move;
import com.neurochess.core.MoveGenerator;
import com.neurochess.core.Side;

public final class Searcher {
    public static final int MATE = 100_000;
    public static final int INF = 1_000_000;
    public static final int NO_MOVE = 0;
    private static final int MAX_PLY = 64;

    private final int[][] moveBuffers = new int[MAX_PLY][MoveGenerator.MAX_MOVES];
    private long nodes;

    public SearchResult search(Board board, int depth) {
        if (depth < 1 || depth >= MAX_PLY) {
            throw new IllegalArgumentException("depth must be between 1 and " + (MAX_PLY - 1));
        }
        nodes = 0;
        int[] moves = moveBuffers[0];
        int count = MoveGenerator.generate(board, moves);
        Side us = board.sideToMove();

        int bestMove = NO_MOVE;
        int bestScore = -INF;
        int alpha = -INF;
        for (int i = 0; i < count; i++) {
            board.makeMove(moves[i]);
            if (board.isInCheck(us)) {
                board.unmakeMove(moves[i]);
                continue;
            }
            int score = -negamax(board, depth - 1, 1, -INF, -alpha);
            board.unmakeMove(moves[i]);
            if (score > bestScore) {
                bestScore = score;
                bestMove = moves[i];
            }
            if (score > alpha) alpha = score;
        }

        if (bestMove == NO_MOVE) {
            bestScore = board.isInCheck(us) ? -MATE : 0;
        }
        return new SearchResult(bestMove, bestScore, nodes, depth);
    }

    private int negamax(Board board, int depth, int ply, int alpha, int beta) {
        nodes++;
        if (board.halfmoveClock() >= 100) return 0;      // fifty-move draw
        if (depth == 0) return Evaluator.evaluate(board);

        int[] moves = moveBuffers[ply];
        int count = MoveGenerator.generate(board, moves);
        Side us = board.sideToMove();
        boolean anyLegal = false;

        for (int i = 0; i < count; i++) {
            board.makeMove(moves[i]);
            if (board.isInCheck(us)) {
                board.unmakeMove(moves[i]);
                continue;
            }
            anyLegal = true;
            int score = -negamax(board, depth - 1, ply + 1, -beta, -alpha);
            board.unmakeMove(moves[i]);
            if (score >= beta) return beta;               // cutoff: opponent will avoid this line
            if (score > alpha) alpha = score;
        }

        if (!anyLegal) {
            return board.isInCheck(us) ? -MATE + ply : 0; // checkmate (sooner is worse) or stalemate
        }
        return alpha;
    }

    /** Baseline benchmark: run from IntelliJ's green arrow. */
    public static void main(String[] args) {
        Searcher searcher = new Searcher();
        Board board = Board.startPosition();
        for (int depth = 1; depth <= 5; depth++) {
            long start = System.nanoTime();
            SearchResult r = searcher.search(board, depth);
            double ms = (System.nanoTime() - start) / 1e6;
            System.out.printf("depth %d: best %s score %d nodes %,d time %.0f ms%n",
                    depth, Move.toUci(r.bestMove()), r.score(), r.nodes(), ms);
        }
    }
}