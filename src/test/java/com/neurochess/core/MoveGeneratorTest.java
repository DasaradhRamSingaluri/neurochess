package com.neurochess.core;

import org.junit.jupiter.api.Test;
import java.util.Arrays;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class MoveGeneratorTest {

    private static int[] generate(String fen) {
        int[] buf = new int[MoveGenerator.MAX_MOVES];
        int n = MoveGenerator.generate(Board.fromFen(fen), buf);
        return Arrays.copyOf(buf, n);
    }

    private static List<String> uci(int[] moves) {
        return Arrays.stream(moves).mapToObj(Move::toUci).toList();
    }

    @Test
    void startPositionHas20Moves() {
        List<String> moves = uci(generate(Board.START_FEN));
        assertEquals(20, moves.size());
        assertTrue(moves.contains("e2e4"));
        assertTrue(moves.contains("g1f3"));
        assertFalse(moves.contains("e2e5"));
    }

    @Test
    void blackHas20MovesAfterE4() {
        int[] moves = generate("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1");
        assertEquals(20, moves.length);
    }

    @Test
    void queenAndKingOnEmptyBoard() {
        // Queen d4 = 26 (27 minus own king on a1's diagonal), king a1 = 3.
        assertEquals(29, generate("k7/8/8/8/3Q4/8/8/K7 w - - 0 1").length);
    }

    @Test
    void pawnPromotionsGenerateAllFourPieces() {
        List<String> moves = uci(generate("8/P7/8/8/8/8/8/K6k w - - 0 1"));
        assertEquals(7, moves.size());           // 4 promotions + 3 king moves
        assertTrue(moves.containsAll(List.of("a7a8q", "a7a8r", "a7a8b", "a7a8n")));
    }

    @Test
    void enPassantIsGenerated() {
        int[] moves = generate("k7/8/8/3pP3/8/8/8/K7 w - d6 0 1");
        assertEquals(5, moves.length);           // e6, exd6 e.p., 3 king moves
        int ep = Arrays.stream(moves)
                .filter(m -> Move.toUci(m).equals("e5d6"))
                .findFirst().orElseThrow();
        assertTrue(Move.isEnPassant(ep));
    }

    @Test
    void bothCastlesGenerated() {
        int[] moves = generate("4k3/8/8/8/8/8/8/R3K2R w KQ - 0 1");
        List<String> list = uci(moves);
        assertEquals(26, moves.length);
        assertTrue(list.contains("e1g1"));
        assertTrue(list.contains("e1c1"));
    }

    @Test
    void cannotCastleThroughAttackedSquare() {
        List<String> list = uci(generate("4kr2/8/8/8/8/8/8/R3K2R w KQ - 0 1"));
        assertFalse(list.contains("e1g1"));      // rook on f8 attacks f1
        assertTrue(list.contains("e1c1"));
    }

    @Test
    void cannotCastleOutOfCheck() {
        List<String> list = uci(generate("4r1k1/8/8/8/8/8/8/R3K2R w KQ - 0 1"));
        assertFalse(list.contains("e1g1"));
        assertFalse(list.contains("e1c1"));
    }

    @Test
    void squareAttackDetection() {
        Board b = Board.startPosition();
        assertTrue(b.isSquareAttacked(Square.parse("e3"), Side.WHITE));
        assertFalse(b.isSquareAttacked(Square.parse("e4"), Side.WHITE));
        assertTrue(b.isSquareAttacked(Square.parse("e6"), Side.BLACK));
    }
}