package com.neurochess.engine;

import com.neurochess.core.Board;
import com.neurochess.core.Move;
import com.neurochess.core.MoveGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

class SearcherTest {

    private static final Evaluator EVALUATOR = new HandcraftedEvaluator();
    private static final String KIWIPETE =
            "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1";

    // ---------- basic search behaviour ----------

    @Test
    void findsMateInOne() {
        Board board = Board.fromFen("6k1/5ppp/8/8/8/8/8/R3K3 w - - 0 1");
        SearchResult r = new Searcher().search(board, 2);
        assertEquals("a1a8", Move.toUci(r.bestMove()));
        assertEquals(Searcher.MATE - 1, r.score());
    }

    @Test
    void capturesFreeQueen() {
        Board board = Board.fromFen("4k3/8/8/3q4/8/8/8/3RK3 w - - 0 1");
        SearchResult r = new Searcher().search(board, 2);
        assertEquals("d1d5", Move.toUci(r.bestMove()));
    }

    @Test
    void checkmatedSideHasNoMove() {
        Board board = Board.fromFen("rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq - 1 3");
        SearchResult r = new Searcher().search(board, 2);
        assertEquals(Searcher.NO_MOVE, r.bestMove());
        assertEquals(-Searcher.MATE, r.score());
    }

    @Test
    void stalemateScoresZero() {
        Board board = Board.fromFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1");
        SearchResult r = new Searcher().search(board, 2);
        assertEquals(Searcher.NO_MOVE, r.bestMove());
        assertEquals(0, r.score());
    }

    @Test
    void searchLeavesBoardUnchanged() {
        Board board = Board.fromFen(KIWIPETE);
        new Searcher().search(board, 3);
        assertEquals(KIWIPETE, board.toFen());
    }

    @Test
    void losingSideTakesDrawByRepetition() {
        // Black is a queen up, so every normal move for White scores about -900.
        // White can repeat an earlier position instead, which counts as a draw.
        Board board = Board.fromFen("4k3/8/8/8/8/8/q7/4K3 w - - 0 1");
        playMoves(board, "e1d1", "a2b2", "d1e1", "b2a2");
        SearchResult r = new Searcher(true, 0).search(board, 3);
        assertEquals("e1d1", Move.toUci(r.bestMove()));
        assertEquals(0, r.score());
    }

    private static void playMoves(Board board, String... ucis) {
        for (String uci : ucis) {
            int[] moves = new int[MoveGenerator.MAX_MOVES];
            int n = MoveGenerator.generateLegal(board, moves);
            boolean found = false;
            for (int i = 0; i < n && !found; i++) {
                if (Move.toUci(moves[i]).equals(uci)) {
                    board.makeMove(moves[i]);
                    found = true;
                }
            }
            assertTrue(found, "illegal move " + uci);
        }
    }


    // ---------- alpha-beta correctness ----------

    /**
     * The main search is compared with a minimax that does no pruning at all. Its leaves use a
     * textbook alpha-beta quiescence search, because a fully unpruned quiescence search grows
     * exponentially on tactical positions. Positions here are kept simple so the test is fast.
     */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1 | 3",
            "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1 | 3",
            "4k3/8/4p3/3p4/8/8/8/3QK3 w - - 0 1 | 3",
            "4k3/8/8/3n4/8/8/8/3QK3 w - - 0 1 | 3"
    })
    void alphaBetaMatchesPlainMinimax(String fen, int depth) {
        Board board = Board.fromFen(fen);
        int expected = minimax(board, depth, 1, true);   // root children start at ply 1
        SearchResult r = new Searcher().search(board, depth);
        assertEquals(expected, r.score());
    }

    // ---------- quiescence search ----------

    /**
     * On simple positions the fully unpruned quiescence reference is cheap, so the real
     * quiescence pruning can be checked against it directly.
     */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "4k3/8/4p3/3p4/8/8/8/3QK3 w - - 0 1 | 2",
            "4k3/8/8/3n4/8/8/8/3QK3 w - - 0 1 | 2",
            "4k3/8/8/3q4/8/8/8/3RK3 w - - 0 1 | 2",
            "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1 | 2"
    })
    void quiescenceMatchesUnprunedReference(String fen, int depth) {
        Board board = Board.fromFen(fen);
        int expected = minimax(board, depth, 1, false);
        SearchResult r = new Searcher().search(board, depth);
        assertEquals(expected, r.score());
    }

    @Test
    void quiescenceAvoidsPoisonedPawn() {
        // Qxd5 wins a pawn but exd5 wins the queen. A search that stops right after the capture
        // would play it; quiescence sees the recapture.
        Board board = Board.fromFen("4k3/8/4p3/3p4/8/8/8/3QK3 w - - 0 1");
        SearchResult r = new Searcher().search(board, 1);
        assertNotEquals("d1d5", Move.toUci(r.bestMove()));
    }

    @Test
    void quiescenceStillTakesFreeMaterial() {
        // The knight on d5 is undefended, so Qxd5 is genuinely good.
        Board board = Board.fromFen("4k3/8/8/3n4/8/8/8/3QK3 w - - 0 1");
        SearchResult r = new Searcher().search(board, 1);
        assertEquals("d1d5", Move.toUci(r.bestMove()));
    }

    // ---------- move ordering ----------

    @Test
    void moveOrderingReducesNodesWithoutChangingScore() {
        SearchResult plain = new Searcher(false, 0).search(Board.startPosition(), 5);
        SearchResult ordered = new Searcher(true, 0).search(Board.startPosition(), 5);
        assertEquals(plain.score(), ordered.score());
        assertTrue(ordered.nodes() < plain.nodes(),
                "ordered " + ordered.nodes() + " vs plain " + plain.nodes());
    }

    // ---------- iterative deepening and time control ----------

    @Test
    void timedSearchRespectsTimeAndReturnsLegalMove() {
        Board board = Board.fromFen(KIWIPETE);
        long start = System.nanoTime();
        SearchResult r = new Searcher().searchTimed(board, 40, 200);
        long ms = (System.nanoTime() - start) / 1_000_000;
        assertTrue(r.depth() >= 1);
        assertTrue(isLegal(board, r.bestMove()));
        assertEquals(KIWIPETE, board.toFen());
        assertTrue(ms < 2_000, "took " + ms + " ms");
    }

    @Test
    void timedSearchStopsEarlyOnForcedMate() {
        Board board = Board.fromFen("6k1/5ppp/8/8/8/8/8/R3K3 w - - 0 1");
        long start = System.nanoTime();
        SearchResult r = new Searcher().searchTimed(board, 30, 5_000);
        long ms = (System.nanoTime() - start) / 1_000_000;
        assertEquals("a1a8", Move.toUci(r.bestMove()));
        assertEquals(Searcher.MATE - 1, r.score());
        assertTrue(ms < 1_000, "took " + ms + " ms");
    }

    @Test
    void iterativeDeepeningMatchesFixedDepthScore() {
        SearchResult fixed = new Searcher().search(Board.fromFen(KIWIPETE), 3);
        SearchResult timed = new Searcher().searchTimed(Board.fromFen(KIWIPETE), 3, 60_000);
        assertEquals(3, timed.depth());
        assertEquals(fixed.score(), timed.score());
    }

    @Test
    void stopCancelsALongSearchButStillReturnsAMove() {
        Searcher searcher = new Searcher();
        Board board = Board.startPosition();
        Thread stopper = new Thread(() -> {
            try {
                Thread.sleep(100);
            } catch (InterruptedException ignored) {
            }
            searcher.stop();
        });
        stopper.start();
        long start = System.nanoTime();
        SearchResult r = searcher.searchTimed(board, 60, 60_000);
        long ms = (System.nanoTime() - start) / 1_000_000;
        assertNotEquals(Searcher.NO_MOVE, r.bestMove());
        assertTrue(ms < 5_000, "took " + ms + " ms");
    }

    // ---------- helpers ----------

    private static boolean isLegal(Board board, int move) {
        int[] moves = new int[MoveGenerator.MAX_MOVES];
        int n = MoveGenerator.generateLegal(board, moves);
        for (int i = 0; i < n; i++) {
            if (moves[i] == move) return true;
        }
        return false;
    }

    /**
     * Reference minimax with no pruning in the main search. pruneQuiescence selects which
     * quiescence reference is used at the leaves.
     */
    private static int minimax(Board board, int depth, int ply, boolean pruneQuiescence) {
        int[] moves = new int[MoveGenerator.MAX_MOVES];
        int n = MoveGenerator.generateLegal(board, moves);
        int best = Integer.MIN_VALUE;
        for (int i = 0; i < n; i++) {
            board.makeMove(moves[i]);
            best = Math.max(best, -child(board, depth - 1, ply, pruneQuiescence));
            board.unmakeMove(moves[i]);
        }
        return best;
    }

    private static int child(Board board, int depth, int ply, boolean pruneQuiescence) {
        if (board.halfmoveClock() >= 100) return 0;
        if (depth == 0) {
            return pruneQuiescence
                    ? quiescenceAlphaBeta(board, -Searcher.INF, Searcher.INF)
                    : quiescenceUnpruned(board);
        }
        int[] moves = new int[MoveGenerator.MAX_MOVES];
        int n = MoveGenerator.generateLegal(board, moves);
        if (n == 0) {
            return board.isInCheck(board.sideToMove()) ? -Searcher.MATE + ply : 0;
        }
        int best = Integer.MIN_VALUE;
        for (int i = 0; i < n; i++) {
            board.makeMove(moves[i]);
            best = Math.max(best, -child(board, depth - 1, ply + 1, pruneQuiescence));
            board.unmakeMove(moves[i]);
        }
        return best;
    }

    /** Stand pat, or the best capture/promotion line. No pruning (only usable on simple positions). */
    private static int quiescenceUnpruned(Board board) {
        int best = EVALUATOR.evaluate(board);
        int[] moves = new int[MoveGenerator.MAX_MOVES];
        int n = MoveGenerator.generateLegal(board, moves);
        for (int i = 0; i < n; i++) {
            if (!Move.isCapture(moves[i]) && !Move.isPromotion(moves[i])) continue;
            board.makeMove(moves[i]);
            best = Math.max(best, -quiescenceUnpruned(board));
            board.unmakeMove(moves[i]);
        }
        return best;
    }

    /** Textbook alpha-beta quiescence, called with a full window so the result is exact. */
    private static int quiescenceAlphaBeta(Board board, int alpha, int beta) {
        int standPat = EVALUATOR.evaluate(board);
        if (standPat >= beta) return beta;
        if (standPat > alpha) alpha = standPat;
        int[] moves = new int[MoveGenerator.MAX_MOVES];
        int n = MoveGenerator.generateLegal(board, moves);
        for (int i = 0; i < n; i++) {
            if (!Move.isCapture(moves[i]) && !Move.isPromotion(moves[i])) continue;
            board.makeMove(moves[i]);
            int score = -quiescenceAlphaBeta(board, -beta, -alpha);
            board.unmakeMove(moves[i]);
            if (score >= beta) return beta;
            if (score > alpha) alpha = score;
        }
        return alpha;

    }

    // ---------- transposition table ----------

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1 | 4",
            "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1 | 4",
            "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1 | 3"
    })
    void transpositionTableDoesNotChangeTheScore(String fen, int depth) {
        SearchResult without = new Searcher(true, 0).search(Board.fromFen(fen), depth);
        SearchResult with = new Searcher(true, 16).search(Board.fromFen(fen), depth);
        assertEquals(without.score(), with.score());
    }

    @Test
    void transpositionTableReducesNodes() {
        SearchResult without = new Searcher(true, 0).search(Board.startPosition(), 5);
        SearchResult with = new Searcher(true, 18).search(Board.startPosition(), 5);
        assertTrue(with.nodes() < without.nodes(),
                "with table " + with.nodes() + " vs without " + without.nodes());
    }

    @Test
    void warmTableGivesTheSameScoreWithFewerNodes() {
        Searcher searcher = new Searcher(true, 18);
        SearchResult first = searcher.search(Board.startPosition(), 4);
        SearchResult second = searcher.search(Board.startPosition(), 4);
        assertEquals(first.score(), second.score());
        assertTrue(second.nodes() < first.nodes());
    }

    // ---------- search upgrades ----------

    @Test
    void strongConfigurationFindsMateInOne() {
        Board board = Board.fromFen("6k1/5ppp/8/8/8/8/8/R3K3 w - - 0 1");
        SearchResult r = new Searcher(SearchConfig.strong(16)).search(board, 4);
        assertEquals("a1a8", Move.toUci(r.bestMove()));
        assertEquals(Searcher.MATE - 1, r.score());
    }

    @Test
    void strongConfigurationStillWinsMaterialAndAvoidsPoison() {
        Searcher strong = new Searcher(SearchConfig.strong(16));
        Board freeQueen = Board.fromFen("4k3/8/8/3q4/8/8/8/3RK3 w - - 0 1");
        assertEquals("d1d5", Move.toUci(strong.search(freeQueen, 4).bestMove()));

        strong.newGame();
        Board poisoned = Board.fromFen("4k3/8/4p3/3p4/8/8/8/3QK3 w - - 0 1");
        assertNotEquals("d1d5", Move.toUci(strong.search(poisoned, 4).bestMove()));
    }

    @Test
    void quietMoveOrderingNeverChangesTheScoreButSavesNodes() {
        SearchConfig basic = new SearchConfig(true, 0, false, false, false, false);
        SearchConfig quiet = new SearchConfig(true, 0, true, false, false, false);
        SearchResult a = new Searcher(basic).search(Board.startPosition(), 5);
        SearchResult b = new Searcher(quiet).search(Board.startPosition(), 5);
        assertEquals(a.score(), b.score());
        assertTrue(b.nodes() < a.nodes(), "quiet ordering " + b.nodes() + " vs basic " + a.nodes());
    }

    @Test
    void strongConfigurationSearchesFarFewerNodes() {
        SearchResult exact = new Searcher(SearchConfig.exact(18)).search(Board.startPosition(), 6);
        SearchResult strong = new Searcher(SearchConfig.strong(18)).search(Board.startPosition(), 6);
        assertTrue(strong.nodes() < exact.nodes(),
                "strong " + strong.nodes() + " vs exact " + exact.nodes());
        assertNotEquals(Searcher.NO_MOVE, strong.bestMove());
    }

    @Test
    void strongConfigurationLeavesTheBoardIntact() {
        Board board = Board.fromFen(KIWIPETE);
        new Searcher(SearchConfig.strong(16)).search(board, 5);
        assertEquals(KIWIPETE, board.toFen());
    }

}