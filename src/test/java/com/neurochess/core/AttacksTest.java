package com.neurochess.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AttacksTest {
    private static long bit(String sq) { return 1L << Square.parse(sq); }

    @Test
    void knightCounts() {
        assertEquals(2, Long.bitCount(Attacks.knight(Square.parse("a1"))));
        assertEquals(8, Long.bitCount(Attacks.knight(Square.parse("e4"))));
    }

    @Test
    void kingCounts() {
        assertEquals(3, Long.bitCount(Attacks.king(Square.parse("a1"))));
        assertEquals(5, Long.bitCount(Attacks.king(Square.parse("e1"))));
        assertEquals(8, Long.bitCount(Attacks.king(Square.parse("d4"))));
    }

    @Test
    void pawnAttacks() {
        assertEquals(bit("d5") | bit("f5"), Attacks.pawn(Side.WHITE, Square.parse("e4")));
        assertEquals(bit("b3"), Attacks.pawn(Side.WHITE, Square.parse("a2")));
        assertEquals(bit("d3") | bit("f3"), Attacks.pawn(Side.BLACK, Square.parse("e4")));
        assertEquals(bit("g6"), Attacks.pawn(Side.BLACK, Square.parse("h7")));
    }

    @Test
    void rookOnEmptyBoardAttacks14Squares() {
        assertEquals(14, Long.bitCount(Attacks.rook(Square.parse("a1"), 0L)));
        assertEquals(14, Long.bitCount(Attacks.rook(Square.parse("d4"), 0L)));
    }

    @Test
    void rookStopsAtBlockerAndIncludesIt() {
        long attacks = Attacks.rook(Square.parse("a1"), bit("a4"));
        assertEquals(10, Long.bitCount(attacks));
        assertNotEquals(0L, attacks & bit("a4"));
        assertEquals(0L, attacks & bit("a5"));
    }

    @Test
    void bishopCounts() {
        assertEquals(13, Long.bitCount(Attacks.bishop(Square.parse("d4"), 0L)));
        long blocked = Attacks.bishop(Square.parse("a1"), bit("c3"));
        assertEquals(bit("b2") | bit("c3"), blocked);
    }

    @Test
    void queenIsRookPlusBishop() {
        assertEquals(27, Long.bitCount(Attacks.queen(Square.parse("d4"), 0L)));
    }
}