package com.neurochess.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MakeUnmakeTest {

    private static int find(Board board, String uci) {
        int[] buf = new int[MoveGenerator.MAX_MOVES];
        int n = MoveGenerator.generate(board, buf);
        for (int i = 0; i < n; i++) {
            if (Move.toUci(buf[i]).equals(uci)) return buf[i];
        }
        throw new AssertionError("Move not generated: " + uci);
    }

    @Test
    void pawnDoublePushSetsEnPassantAndFlipsSide() {
        Board b = Board.startPosition();
        b.makeMove(find(b, "e2e4"));
        assertEquals("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1", b.toFen());
    }

    @Test
    void blackMoveIncrementsFullmoveAndHalfmoveCounts() {
        Board b = Board.startPosition();
        b.makeMove(find(b, "e2e4"));
        b.makeMove(find(b, "g8f6"));
        assertEquals("rnbqkb1r/pppppppp/5n2/8/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 1 2", b.toFen());
    }

    @Test
    void kingsideCastleMovesRookAndClearsRights() {
        Board b = Board.fromFen("4k3/8/8/8/8/8/8/R3K2R w KQ - 0 1");
        b.makeMove(find(b, "e1g1"));
        assertEquals("4k3/8/8/8/8/8/8/R4RK1 b - - 1 1", b.toFen());
    }

    @Test
    void enPassantRemovesTheCapturedPawn() {
        Board b = Board.fromFen("k7/8/8/3pP3/8/8/8/K7 w - d6 0 1");
        b.makeMove(find(b, "e5d6"));
        assertEquals("k7/8/3P4/8/8/8/8/K7 b - - 0 1", b.toFen());
    }

    @Test
    void promotionCaptureOnRookSquareRemovesCastlingRight() {
        Board b = Board.fromFen("r3k2r/1P6/8/8/8/8/8/4K3 w kq - 0 1");
        b.makeMove(find(b, "b7a8q"));
        assertEquals("Q3k2r/8/8/8/8/8/8/4K3 b k - 0 1", b.toFen());
    }

    @Test
    void unmakeRestoresEveryPositionExactly() {
        String[] fens = {
                Board.START_FEN,
                "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
                "k7/8/8/3pP3/8/8/8/K7 w - d6 0 1",
                "r3k2r/1P6/8/8/8/8/8/4K3 w kq - 0 1",
                "r3k2r/8/8/8/8/8/8/4K3 b kq - 0 1"
        };
        for (String fen : fens) {
            Board b = Board.fromFen(fen);
            int[] moves = new int[MoveGenerator.MAX_MOVES];
            int n = MoveGenerator.generate(b, moves);
            assertTrue(n > 0);
            for (int i = 0; i < n; i++) {
                b.makeMove(moves[i]);
                b.unmakeMove(moves[i]);
                assertEquals(fen, b.toFen(), "after make/unmake of " + Move.toUci(moves[i]));
            }
        }
    }
}