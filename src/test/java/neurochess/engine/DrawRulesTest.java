package com.neurochess.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class DrawRulesTest {

    private static void play(Board board, String... ucis) {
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

    @Test
    void repetitionCountsEarlierOccurrences() {
        Board board = Board.startPosition();
        play(board, "g1f3", "g8f6");
        assertEquals(0, board.repetitionCount());
        assertFalse(board.isRepetition());

        play(board, "f3g1", "f6g8");                 // back to the start position
        assertEquals(1, board.repetitionCount());
        assertTrue(board.isRepetition());

        play(board, "g1f3", "g8f6", "f3g1", "f6g8"); // and again
        assertEquals(2, board.repetitionCount());
    }

    @Test
    void repetitionResetsAfterAnIrreversibleMove() {
        Board board = Board.startPosition();
        play(board, "g1f3", "g8f6", "f3g1", "f6g8");
        assertEquals(1, board.repetitionCount());

        play(board, "e2e4");
        assertEquals(0, board.repetitionCount());
        play(board, "e7e5", "g1f3", "g8f6", "f3g1", "f6g8");
        assertEquals(1, board.repetitionCount());    // counted from the new position only
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "4k3/8/8/8/8/8/8/4K3 w - - 0 1",         // king vs king
            "4k3/8/8/8/8/8/8/3NK3 w - - 0 1",        // king and knight vs king
            "4k3/8/8/8/8/8/8/2B1K3 w - - 0 1",       // king and bishop vs king
            "4kb2/8/8/8/8/8/8/2B1K3 w - - 0 1"       // bishops on the same colour
    })
    void deadPositionsAreDetected(String fen) {
        assertTrue(Board.fromFen(fen).isInsufficientMaterial());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            Board.START_FEN,
            "4k3/8/8/8/8/8/4P3/4K3 w - - 0 1",       // a pawn can promote
            "4k3/8/8/8/8/8/8/R3K3 w - - 0 1",        // a rook can mate
            "4k3/8/8/8/8/8/8/2NNK3 w - - 0 1",       // two knights: mate is possible
            "2b1k3/8/8/8/8/8/8/2B1K3 w - - 0 1"      // bishops on opposite colours
    })
    void positionsWithMatingMaterialAreNotDead(String fen) {
        assertFalse(Board.fromFen(fen).isInsufficientMaterial());
    }
}