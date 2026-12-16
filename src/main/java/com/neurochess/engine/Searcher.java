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

    /** Maximum nominal search depth. */
    private static final int MAX_PLY = 64;
    /** Buffer size: nominal depth plus room for quiescence capture chains. */
    private static final int BUFFER_PLY = 128;
    private static final int PRIORITY_SCORE = 2_000_000;
    private static final int TT_MOVE_SCORE = 3_000_000;
    private static final int DEFAULT_TT_BITS = 20;

    private final int[][] moveBuffers = new int[BUFFER_PLY][MoveGenerator.MAX_MOVES];
    private final int[][] scoreBuffers = new int[BUFFER_PLY][MoveGenerator.MAX_MOVES];
    private final boolean moveOrdering;
    private final TranspositionTable tt;           // null when disabled

    private long nodes;
    private long deadline = Long.MAX_VALUE;
    private boolean checkTime;                     // false for depth 1 so it always completes
    private boolean stopped;                       // only touched by the searching thread
    private volatile boolean stopRequested;        // set from another thread via stop()

    public Searcher() {
        this(true, DEFAULT_TT_BITS);
    }

    /** Pass false to disable move ordering (used to measure how much it helps). */
    public Searcher(boolean moveOrdering) {
        this(moveOrdering, DEFAULT_TT_BITS);
    }

    /** ttBits is the log2 of the table size; 0 or less disables the transposition table. */
    public Searcher(boolean moveOrdering, int ttBits) {
        this.moveOrdering = moveOrdering;
        this.tt = ttBits > 0 ? new TranspositionTable(ttBits) : null;
    }

    /** Asks a running timed search to finish as soon as possible. Safe to call from another thread. */
    public void stop() {
        stopRequested = true;
    }

    /** Forgets everything the transposition table knows (use when a new game starts). */
    public void clearTranspositionTable() {
        if (tt != null) tt.clear();
    }

    /** Fixed-depth search with no time limit. */
    public SearchResult search(Board board, int depth) {
        checkDepth(depth);
        nodes = 0;
        stopped = false;
        stopRequested = false;
        checkTime = false;
        deadline = Long.MAX_VALUE;
        if (tt != null) tt.newSearch();
        return searchRoot(board, depth, NO_MOVE);
    }

    /**
     * Iterative deepening: searches depth 1, 2, 3, ... until maxDepth, the time limit, stop(),
     * or a forced mate. Returns the result of the last COMPLETED depth. Depth 1 always completes,
     * so a legal move is always returned when one exists.
     */
    public SearchResult searchTimed(Board board, int maxDepth, long timeLimitMillis) {
        checkDepth(maxDepth);
        nodes = 0;
        stopped = false;
        stopRequested = false;
        deadline = System.nanoTime() + timeLimitMillis * 1_000_000L;
        if (tt != null) tt.newSearch();

        SearchResult best = null;
        int priorityMove = NO_MOVE;
        for (int depth = 1; depth <= maxDepth; depth++) {
            checkTime = depth > 1;
            SearchResult result = searchRoot(board, depth, priorityMove);
            if (stopped) break;                         // discard the unfinished iteration
            best = result;
            priorityMove = result.bestMove();
            if (result.bestMove() == NO_MOVE) break;    // checkmate or stalemate
            if (Math.abs(result.score()) >= MATE - MAX_PLY) break;   // forced mate found
        }
        return new SearchResult(best.bestMove(), best.score(), nodes, best.depth());
    }

    private static void checkDepth(int depth) {
        if (depth < 1 || depth >= MAX_PLY) {
            throw new IllegalArgumentException("depth must be between 1 and " + (MAX_PLY - 1));
        }
    }

    private SearchResult searchRoot(Board board, int depth, int priorityMove) {
        int[] moves = moveBuffers[0];
        int[] scores = scoreBuffers[0];
        int count = MoveGenerator.generate(board, moves);
        if (moveOrdering) {
            scoreMoves(board, moves, scores, count);
            for (int i = 0; i < count; i++) {
                if (moves[i] == priorityMove) scores[i] = PRIORITY_SCORE;
            }
        }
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
            if (stopped) {
                return new SearchResult(bestMove, bestScore, nodes, depth);   // caller discards it
            }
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
        if (board.halfmoveClock() >= 100) return 0;      // fifty-move draw
        if (depth == 0) return quiescence(board, ply, alpha, beta);
        if (board.halfmoveClock() >= 100) return 0;      // fifty-move draw
        if (board.isRepetition() || board.isInsufficientMaterial()) return 0;   // draw
        if (depth == 0) return quiescence(board, ply, alpha, beta);

        nodes++;
        if (timeIsUp()) stopped = true;
        if (stopped) return 0;

        final int originalAlpha = alpha;
        final long key = board.hash();

        // Transposition table: reuse a result searched at least as deeply, and remember its best move.
        int ttMove = NO_MOVE;
        if (tt != null) {
            int slot = tt.probe(key);
            if (slot >= 0) {
                ttMove = tt.move(slot);
                if (tt.depth(slot) >= depth) {
                    int stored = TranspositionTable.fromTable(tt.score(slot), ply);
                    int flag = tt.flag(slot);
                    if (flag == TranspositionTable.EXACT) {
                        return Math.max(alpha, Math.min(beta, stored));
                    }
                    if (flag == TranspositionTable.LOWER && stored >= beta) return beta;
                    if (flag == TranspositionTable.UPPER && stored <= alpha) return alpha;
                }
            }
        }

        int[] moves = moveBuffers[ply];
        int[] scores = scoreBuffers[ply];
        int count = MoveGenerator.generate(board, moves);
        if (moveOrdering) {
            scoreMoves(board, moves, scores, count);
            if (ttMove != NO_MOVE) {
                for (int i = 0; i < count; i++) {
                    if (moves[i] == ttMove) {
                        scores[i] = TT_MOVE_SCORE;
                        break;
                    }
                }
            }
        }

        Side us = board.sideToMove();
        boolean anyLegal = false;
        int bestMove = NO_MOVE;

        for (int i = 0; i < count; i++) {
            if (moveOrdering) pickBest(moves, scores, i, count);
            int move = moves[i];
            board.makeMove(move);
            if (board.isInCheck(us)) {
                board.unmakeMove(move);
                continue;
            }
            anyLegal = true;
            int score = -negamax(board, depth - 1, ply + 1, -beta, -alpha);
            board.unmakeMove(move);
            if (stopped) return 0;
            if (score >= beta) {                          // cutoff: opponent will avoid this line
                if (tt != null) {
                    tt.store(key, depth, TranspositionTable.toTable(beta, ply),
                            TranspositionTable.LOWER, move);
                }
                return beta;
            }
            if (score > alpha) {
                alpha = score;
                bestMove = move;
            }
        }

        if (!anyLegal) {
            return board.isInCheck(us) ? -MATE + ply : 0; // checkmate (sooner is worse) or stalemate
        }

        if (tt != null) {
            int flag = alpha > originalAlpha ? TranspositionTable.EXACT : TranspositionTable.UPPER;
            tt.store(key, depth, TranspositionTable.toTable(alpha, ply), flag, bestMove);
        }
        return alpha;
    }

    /**
     * Quiescence search: at the depth limit, keep searching captures and promotions until the
     * position is quiet, then evaluate. This stops the engine from judging a position in the
     * middle of an exchange (the "horizon effect").
     *
     * "Stand pat": the side to move may decline every capture, so its score is at least the
     * static evaluation. Known limitation: checks are not searched here.
     */
    private int quiescence(Board board, int ply, int alpha, int beta) {
        nodes++;
        if (timeIsUp()) stopped = true;
        if (stopped) return 0;

        int standPat = Evaluator.evaluate(board);
        if (ply >= BUFFER_PLY - 1) return standPat;       // safety net for absurdly long chains
        if (standPat >= beta) return beta;
        if (standPat > alpha) alpha = standPat;

        int[] moves = moveBuffers[ply];
        int[] scores = scoreBuffers[ply];
        int generated = MoveGenerator.generate(board, moves);

        int count = 0;                                    // keep only captures and promotions
        for (int i = 0; i < generated; i++) {
            if (Move.isCapture(moves[i]) || Move.isPromotion(moves[i])) {
                moves[count++] = moves[i];
            }
        }
        if (moveOrdering) scoreMoves(board, moves, scores, count);

        Side us = board.sideToMove();
        for (int i = 0; i < count; i++) {
            if (moveOrdering) pickBest(moves, scores, i, count);
            board.makeMove(moves[i]);
            if (board.isInCheck(us)) {
                board.unmakeMove(moves[i]);
                continue;
            }
            int score = -quiescence(board, ply + 1, -beta, -alpha);
            board.unmakeMove(moves[i]);
            if (stopped) return 0;
            if (score >= beta) return beta;
            if (score > alpha) alpha = score;
        }
        return alpha;
    }

    private boolean timeIsUp() {
        return checkTime && (nodes & 1023) == 0
                && (stopRequested || System.nanoTime() >= deadline);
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

    // ---------- benchmark ----------

    public static void main(String[] args) {
        Board board = Board.startPosition();
        for (int depth = 1; depth <= 6; depth++) {
            report("plain       ", new Searcher(false, 0), board, depth);
            report("ordered     ", new Searcher(true, 0), board, depth);
            report("ordered + TT", new Searcher(true, 20), board, depth);
        }
        for (long ms : new long[] {100, 1000, 3000}) {
            long start = System.nanoTime();
            SearchResult r = new Searcher().searchTimed(board, MAX_PLY - 1, ms);
            double elapsed = (System.nanoTime() - start) / 1e6;
            System.out.printf("timed %d ms: depth %d, best %s, score %d, nodes %,d, %.0f ms, %.2f M nodes/s%n",
                    ms, r.depth(), Move.toUci(r.bestMove()), r.score(), r.nodes(),
                    elapsed, r.nodes() / (elapsed / 1000.0) / 1e6);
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