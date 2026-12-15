package com.neurochess.engine;

import com.neurochess.core.Board;
import com.neurochess.core.Move;
import com.neurochess.core.MoveGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class SearcherTest {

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

    // ---------- alpha-beta correctness ----------

    @ParameterizedTest
    @ValueSource(strings = {
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
            "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
            "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1",
            "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1",
            "rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8"
    })
    void alphaBetaMatchesPlainMinimax(String fen) {
        Board board = Board.fromFen(fen);
        int expected = minimax(board, 3, 1);          // root children start at ply 1
        SearchResult r = new Searcher().search(board, 3);
        assertEquals(expected, r.score());
    }

    // ---------- move ordering ----------

    @Test
    void moveOrderingReducesNodesWithoutChangingScore() {
        SearchResult plain = new Searcher(false).search(Board.fromFen(KIWIPETE), 4);
        SearchResult ordered = new Searcher(true).search(Board.fromFen(KIWIPETE), 4);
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
        SearchResult fixed = new Searcher().search(Board.fromFen(KIWIPETE), 4);
        SearchResult timed = new Searcher().searchTimed(Board.fromFen(KIWIPETE), 4, 60_000);
        assertEquals(4, timed.depth());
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

    /** Reference implementation: no pruning at all. Returns the best score for the root side. */
    private static int minimax(Board board, int depth, int ply) {
        int[] moves = new int[MoveGenerator.MAX_MOVES];
        int n = MoveGenerator.generateLegal(board, moves);
        int best = Integer.MIN_VALUE;
        for (int i = 0; i < n; i++) {
            board.makeMove(moves[i]);
            best = Math.max(best, -child(board, depth - 1, ply));
            board.unmakeMove(moves[i]);
        }
        return best;
    }

    private static int child(Board board, int depth, int ply) {
        if (board.halfmoveClock() >= 100) return 0;
        if (depth == 0) return Evaluator.evaluate(board);
        int[] moves = new int[MoveGenerator.MAX_MOVES];
        int n = MoveGenerator.generateLegal(board, moves);
        if (n == 0) {
            return board.isInCheck(board.sideToMove()) ? -Searcher.MATE + ply : 0;
        }
        int best = Integer.MIN_VALUE;
        for (int i = 0; i < n; i++) {
            board.makeMove(moves[i]);
            best = Math.max(best, -child(board, depth - 1, ply + 1));
            board.unmakeMove(moves[i]);
        }
        return best;
    }
}