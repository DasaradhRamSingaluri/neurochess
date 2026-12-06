package com.neurochess.engine;

import com.neurochess.core.Board;
import com.neurochess.core.Move;
import com.neurochess.core.MoveGenerator;
import com.neurochess.core.PieceType;
import com.neurochess.core.Side;

public final class Searcher {
    public static final int MATE = 100_000;
    public static final int INF = 1_000_000;
    public static final int NO_MOVE = 0;
    private static final int MAX_PLY = 64;

    private final int[][] moveBuffers = new int[MAX_PLY][MoveGenerator.MAX_MOVES];
    private final int[][] scoreBuffers = new int[MAX_PLY][MoveGenerator.MAX_MOVES];
    private final boolean moveOrdering;
    private long nodes;

    public Searcher() {
        this(true);
    }

    /** Pass false to disable move ordering (used to measure how much it helps). */
    public Searcher(boolean moveOrdering) {
        this.moveOrdering = moveOrdering;
    }

    public SearchResult search(Board board, int depth) {
        if (depth < 1 || depth >= MAX_PLY) {
            throw new IllegalArgumentException("depth must be between 1 and " + (MAX_PLY - 1));
        }
        nodes = 0;
        int[] moves = moveBuffers[0];
        int[] scores = scoreBuffers[0];
        int count = MoveGenerator.generate(board, moves);
        if (moveOrdering) scoreMoves(board, moves, scores, count);
        Side us = board.sideToMove();

        int bestMove = NO_MOVE;
        int bestScore = -INF;
        int alpha = -INF;
        for (int i = 0; i < count; i++) {
            if (moveOrdering) pickBest(moves, scores, i, count);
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
        int[] scores = scoreBuffers[ply];
        int count = MoveGenerator.generate(board, moves);
        if (moveOrdering) scoreMoves(board, moves, scores, count);
        Side us = board.sideToMove();
        boolean anyLegal = false;

        for (int i = 0; i < count; i++) {
            if (moveOrdering) pickBest(moves, scores, i, count);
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

    // ---------- move ordering ----------

    private static void scoreMoves(Board board, int[] moves, int[] scores, int count) {
        for (int i = 0; i < count; i++) {
            scores[i] = moveScore(board, moves[i]);
        }
    }

    /** Promotions first, then captures by MVV-LVA, then quiet moves. */
    private static int moveScore(Board board, int move) {
        int score = 0;
        if (Move.isPromotion(move)) {
            score += 1500 + 10 * Move.promotionType(move).ordinal();
        }
        if (Move.isCapture(move)) {
            int victim = Move.isEnPassant(move)
                    ? PieceType.PAWN.ordinal()
                    : board.pieceTypeAt(Move.to(move));
            int attacker = board.pieceTypeAt(Move.from(move));
            score += 1000 + 10 * victim - attacker;
        }
        return score;
    }

    /** Selection step: moves the best remaining move into position `start`. */
    private static void pickBest(int[] moves, int[] scores, int start, int count) {
        int best = start;
        for (int j = start + 1; j < count; j++) {
            if (scores[j] > scores[best]) best = j;
        }
        if (best != start) {
            int m = moves[start];
            moves[start] = moves[best];
            moves[best] = m;
            int s = scores[start];
            scores[start] = scores[best];
            scores[best] = s;
        }
    }

    /** Compares unordered and ordered search on the start position. */
    public static void main(String[] args) {
        Board board = Board.startPosition();
        for (int depth = 1; depth <= 6; depth++) {
            report("plain  ", new Searcher(false), board, depth);
            report("ordered", new Searcher(true), board, depth);
        }
    }

    private static void report(String label, Searcher searcher, Board board, int depth) {
        long start = System.nanoTime();
        SearchResult r = searcher.search(board, depth);
        double ms = (System.nanoTime() - start) / 1e6;
        System.out.printf("%s depth %d: best %s score %d nodes %,d time %.0f ms%n",
                label, depth, Move.toUci(r.bestMove()), r.score(), r.nodes(), ms);
    }
}