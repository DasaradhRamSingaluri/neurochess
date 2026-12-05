package com.neurochess.core;

import org.junit.jupiter.api.Test;
import java.util.Arrays;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class LegalMoveTest {

    private static List<String> legal(String fen) {
        Board b = Board.fromFen(fen);
        int[] buf = new int[MoveGenerator.MAX_MOVES];
        int n = MoveGenerator.generateLegal(b, buf);
        assertEquals(fen, b.toFen(), "generateLegal must leave the board unchanged");
        return Arrays.stream(buf, 0, n).mapToObj(Move::toUci).toList();
    }

    @Test
    void startPositionHas20LegalMoves() {
        assertEquals(20, legal(Board.START_FEN).size());
    }

    @Test
    void kingInCheckMustEscape() {
        // Black rook on a1 checks the king on e1 along the first rank.
        List<String> moves = legal("4k3/8/8/8/8/8/8/r3K3 w - - 0 1");
        assertEquals(3, moves.size());
        assertTrue(moves.containsAll(List.of("e1d2", "e1e2", "e1f2")));
    }

    @Test
    void pinnedKnightCannotMove() {
        // Knight on e2 is pinned to the king on e1 by the rook on e8.
        List<String> moves = legal("4r1k1/8/8/8/8/8/4N3/4K3 w - - 0 1");
        assertEquals(4, moves.size());
        assertTrue(moves.stream().noneMatch(m -> m.startsWith("e2")));
    }

    @Test
    void foolsMateIsCheckmate() {
        String fen = "rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq - 1 3";
        assertEquals(0, legal(fen).size());
        assertTrue(Board.fromFen(fen).isInCheck(Side.WHITE));
    }

    @Test
    void stalemateHasNoMovesAndNoCheck() {
        String fen = "7k/5Q2/6K1/8/8/8/8/8 b - - 0 1";
        assertEquals(0, legal(fen).size());
        assertFalse(Board.fromFen(fen).isInCheck(Side.BLACK));
    }
}