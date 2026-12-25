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
    /** Buffer size: nominal depth plus room for extensions and quiescence capture chains. */
    private static final int BUFFER_PLY = 128;

    private static final int MATE_BOUND = MATE - 256;
    private static final int DEFAULT_TT_BITS = 20;

    // Move-ordering scores (higher is searched first).
    private static final int TT_MOVE_SCORE = 1_500_000_000;
    private static final int PROMOTION_BONUS = 2_000_000;
    private static final int CAPTURE_BONUS = 1_000_000;
    private static final int KILLER_1 = 900_000;
    private static final int KILLER_2 = 800_000;
    private static final int HISTORY_LIMIT = 500_000;

    // Heuristic search parameters.
    private static final int NULL_MOVE_REDUCTION = 2;
    private static final int LMR_MIN_DEPTH = 3;
    private static final int LMR_FULL_DEPTH_MOVES = 4;

    private final int[][] moveBuffers = new int[BUFFER_PLY][MoveGenerator.MAX_MOVES];
    private final int[][] scoreBuffers = new int[BUFFER_PLY][MoveGenerator.MAX_MOVES];
    private final int[][] killers = new int[BUFFER_PLY][2];
    private final int[][][] history = new int[2][64][64];

    private final boolean moveOrdering;
    private final boolean quietOrdering;
    private final boolean useNullMove;
    private final boolean useLmr;
    private final boolean useCheckExtensions;
    private final TranspositionTable tt;           // null when disabled
    private final Evaluator evaluator;

    private long nodes;
    private long deadline = Long.MAX_VALUE;
    private boolean checkTime;                     // legacy timed search lets depth 1 complete
    private boolean stopped;                       // only touched by the searching thread
    private volatile boolean stopRequested;        // set from another thread via stop()
    private boolean strictDeadline;

    public Searcher() {
        this(SearchConfig.exact(DEFAULT_TT_BITS));
    }

    /** Pass false to disable move ordering (used to measure how much it helps). */
    public Searcher(boolean moveOrdering) {
        this(moveOrdering, DEFAULT_TT_BITS);
    }

    /** ttBits is the log2 of the table size; 0 or less disables the transposition table. */
    public Searcher(boolean moveOrdering, int ttBits) {
        this(new SearchConfig(moveOrdering, ttBits, moveOrdering, false, false, false));
    }

    public Searcher(SearchConfig config) {
        this(config, new HandcraftedEvaluator());
    }

    /** Binds one evaluator for this searcher's lifetime, keeping transposition-table scores consistent. */
    public Searcher(SearchConfig config, Evaluator evaluator) {
        this.evaluator = java.util.Objects.requireNonNull(evaluator, "evaluator");
        this.moveOrdering = config.moveOrdering();
        this.quietOrdering = config.moveOrdering() && config.quietOrdering();
        this.useNullMove = config.nullMove();
        this.useLmr = config.lateMoveReductions();
        this.useCheckExtensions = config.checkExtensions();
        this.tt = config.ttBits() > 0 ? new TranspositionTable(config.ttBits()) : null;
    }

    /** Asks a running timed search to finish as soon as possible. Safe to call from another thread. */
    public void stop() {
        stopRequested = true;
    }

    /** Forgets everything the transposition table knows. */
    public void clearTranspositionTable() {
        if (tt != null) tt.clear();
    }

    /** Resets all learned search state (table, killers, history). Call when a new game starts. */
    public void newGame() {
        clearTranspositionTable();
        for (int[][] side : history) {
            for (int[] row : side) java.util.Arrays.fill(row, 0);
        }
        clearKillers();
    }

    private void clearKillers() {
        for (int[] k : killers) {
            k[0] = 0;
            k[1] = 0;
        }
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
        clearKillers();
        return searchRoot(board, depth, NO_MOVE);
    }

    /**
     * Iterative deepening: searches depth 1, 2, 3, ... until maxDepth, the time limit, stop(),
     * or a forced mate. Returns the result of the last COMPLETED depth. Depth 1 always completes,
     * so a legal move is always returned when one exists.
     */
    public SearchResult searchTimed(Board board, int maxDepth, long timeLimitMillis) {
        return searchTimed(board, maxDepth, timeLimitMillis, Long.MAX_VALUE, false);
    }

    /**
     * Timed search bounded by both a relative time budget and an absolute monotonic deadline.
     * Unlike the legacy overload, this may interrupt depth 1 and then returns a legal fallback move.
     */
    public SearchResult searchTimed(Board board, int maxDepth, long timeLimitMillis, long hardDeadlineNanos) {
        return searchTimed(board, maxDepth, timeLimitMillis, hardDeadlineNanos, true);
    }

    private SearchResult searchTimed(Board board, int maxDepth, long timeLimitMillis,
                                     long hardDeadlineNanos, boolean enforceHardDeadline) {
        checkDepth(maxDepth);
        nodes = 0;
        stopped = false;
        stopRequested = false;
        long startedAt = System.nanoTime();
        deadline = Math.min(startedAt + Math.max(0, timeLimitMillis) * 1_000_000L, hardDeadlineNanos);
        strictDeadline = enforceHardDeadline;
        if (tt != null) tt.newSearch();
        clearKillers();

        SearchResult best = null;
        int priorityMove = NO_MOVE;
        for (int depth = 1; depth <= maxDepth; depth++) {
            checkTime = enforceHardDeadline || depth > 1;
            SearchResult result = searchRoot(board, depth, priorityMove);
            if (stopped) break;                         // discard the unfinished iteration
            best = result;
            priorityMove = result.bestMove();
            if (result.bestMove() == NO_MOVE) break;    // checkmate or stalemate
            if (Math.abs(result.score()) >= MATE - MAX_PLY) break;   // forced mate found
        }
        if (best == null) {
            int legalCount = MoveGenerator.generateLegal(board, moveBuffers[0]);
            int fallbackMove = legalCount == 0 ? NO_MOVE : moveBuffers[0][0];
            best = new SearchResult(fallbackMove, 0, nodes, 0);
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
        if (moveOrdering) scoreMoves(board, moves, scores, count, 0, priorityMove);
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
            int score = -negamax(board, depth - 1, 1, -INF, -alpha, true);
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

    private int negamax(Board board, int depth, int ply, int alpha, int beta, boolean allowNull) {
        if (board.halfmoveClock() >= 100) return 0;                              // fifty-move draw
        if (board.isRepetition() || board.isInsufficientMaterial()) return 0;    // draw
        if (depth <= 0) return quiescence(board, ply, alpha, beta);
        if (ply >= BUFFER_PLY - 2) return evaluator.evaluate(board);             // safety net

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

        final Side us = board.sideToMove();
        final boolean inCheck = board.isInCheck(us);

        // Null-move pruning: if passing the turn still beats beta, this position is almost certainly
        // too good for the opponent to allow. Skipped in check, without pieces (zugzwang), and twice in a row.
        if (useNullMove && allowNull && !inCheck && depth >= 3 && beta < MATE_BOUND
                && hasNonPawnMaterial(board, us) && evaluator.evaluate(board) >= beta) {
            board.makeNullMove();
            int score = -negamax(board, depth - 1 - NULL_MOVE_REDUCTION, ply + 1, -beta, -beta + 1, false);
            board.unmakeNullMove();
            if (stopped) return 0;
            if (score >= beta) return beta;
        }

        int[] moves = moveBuffers[ply];
        int[] scores = scoreBuffers[ply];
        int count = MoveGenerator.generate(board, moves);
        if (moveOrdering) scoreMoves(board, moves, scores, count, ply, ttMove);

        final int side = us.ordinal();
        int legal = 0;
        int bestMove = NO_MOVE;

        for (int i = 0; i < count; i++) {
            if (moveOrdering) pickBest(moves, scores, i, count);
            final int move = moves[i];
            board.makeMove(move);
            if (board.isInCheck(us)) {
                board.unmakeMove(move);
                continue;
            }
            legal++;

            final boolean quiet = !Move.isCapture(move) && !Move.isPromotion(move);
            final boolean lmrCandidate = useLmr && quiet && !inCheck
                    && depth >= LMR_MIN_DEPTH && legal > LMR_FULL_DEPTH_MOVES;
            boolean givesCheck = false;
            if (useCheckExtensions || lmrCandidate) {
                givesCheck = board.isInCheck(board.sideToMove());
            }

            int newDepth = depth - 1;
            if (useCheckExtensions && givesCheck && ply < MAX_PLY - 1) newDepth++;   // check extension

            int score;
            if (lmrCandidate && !givesCheck) {
                // Late quiet move: try one ply shallower with a null window; re-search only if it looks good.
                score = -negamax(board, newDepth - 1, ply + 1, -alpha - 1, -alpha, true);
                if (score > alpha) score = -negamax(board, newDepth, ply + 1, -beta, -alpha, true);
            } else {
                score = -negamax(board, newDepth, ply + 1, -beta, -alpha, true);
            }
            board.unmakeMove(move);
            if (stopped) return 0;

            if (score >= beta) {                          // cutoff: opponent will avoid this line
                if (quiet && quietOrdering) recordCutoff(side, ply, depth, move);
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

        if (legal == 0) {
            return inCheck ? -MATE + ply : 0;             // checkmate (sooner is worse) or stalemate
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

        int standPat = evaluator.evaluate(board);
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
        if (moveOrdering) {
            for (int i = 0; i < count; i++) scores[i] = captureScore(board, moves[i]);
        }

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
        return checkTime && (strictDeadline || (nodes & 1023) == 0)
                && (stopRequested || System.nanoTime() >= deadline);
    }

    private static boolean hasNonPawnMaterial(Board board, Side side) {
        return (board.pieces(side, PieceType.KNIGHT) | board.pieces(side, PieceType.BISHOP)
                | board.pieces(side, PieceType.ROOK) | board.pieces(side, PieceType.QUEEN)) != 0;
    }

    // ---------- move ordering ----------

    /** Orders a node's moves: table move, promotions, captures (MVV-LVA), killers, then history. */
    private void scoreMoves(Board board, int[] moves, int[] scores, int count, int ply, int ttMove) {
        int side = board.sideToMove().ordinal();
        for (int i = 0; i < count; i++) {
            int move = moves[i];
            int s = captureScore(board, move);
            if (s == 0 && quietOrdering) {                // a quiet move
                if (move == killers[ply][0]) {
                    s = KILLER_1;
                } else if (move == killers[ply][1]) {
                    s = KILLER_2;
                } else {
                    s = history[side][Move.from(move)][Move.to(move)];
                }
            }
            if (move == ttMove) s = TT_MOVE_SCORE;
            scores[i] = s;
        }
    }

    /** Promotions and captures only (by MVV-LVA); 0 for quiet moves. */
    private static int captureScore(Board board, int move) {
        int score = 0;
        if (Move.isPromotion(move)) {
            score += PROMOTION_BONUS + 10 * Move.promotionType(move).ordinal();
        }
        if (Move.isCapture(move)) {
            int victim = Move.isEnPassant(move)
                    ? PieceType.PAWN.ordinal()
                    : board.pieceTypeAt(Move.to(move));
            int attacker = board.pieceTypeAt(Move.from(move));
            score += CAPTURE_BONUS + 10 * victim - attacker;
        }
        return score;
    }

    /** A quiet move caused a beta cutoff: remember it as a killer and raise its history score. */
    private void recordCutoff(int side, int ply, int depth, int move) {
        if (killers[ply][0] != move) {
            killers[ply][1] = killers[ply][0];
            killers[ply][0] = move;
        }
        int from = Move.from(move);
        int to = Move.to(move);
        int value = history[side][from][to] + depth * depth;
        history[side][from][to] = value;
        if (value > HISTORY_LIMIT) {
            for (int[][] s : history) {
                for (int[] row : s) {
                    for (int i = 0; i < row.length; i++) row[i] >>= 1;
                }
            }
        }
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
        SearchConfig[] configs = {SearchConfig.basic(), SearchConfig.exact(20), SearchConfig.strong(20)};
        String[] names = {"basic ", "exact ", "strong"};

        for (int depth = 1; depth <= 6; depth++) {
            for (int c = 0; c < configs.length; c++) {
                report(names[c], new Searcher(configs[c]), board, depth);
            }
        }
        for (long ms : new long[] {1000, 3000}) {
            for (int c = 1; c < configs.length; c++) {
                long start = System.nanoTime();
                SearchResult r = new Searcher(configs[c]).searchTimed(board, MAX_PLY - 1, ms);
                double elapsed = (System.nanoTime() - start) / 1e6;
                System.out.printf("%s timed %d ms: depth %d, best %s, score %d, nodes %,d, %.2f M nodes/s%n",
                        names[c], ms, r.depth(), Move.toUci(r.bestMove()), r.score(), r.nodes(),
                        r.nodes() / (elapsed / 1000.0) / 1e6);
            }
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