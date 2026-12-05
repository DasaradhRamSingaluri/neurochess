package com.neurochess.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MoveTest {
    @Test
    void encodesAndDecodesFields() {
        int e2 = Square.parse("e2");
        int e4 = Square.parse("e4");
        int m = Move.of(e2, e4, Move.DOUBLE_PUSH);
        assertEquals(e2, Move.from(m));
        assertEquals(e4, Move.to(m));
        assertTrue(Move.isDoublePush(m));
        assertFalse(Move.isCapture(m));
        assertFalse(Move.isPromotion(m));
        assertEquals("e2e4", Move.toUci(m));
    }

    @Test
    void promotionsAndCaptures() {
        int g7 = Square.parse("g7");
        int h8 = Square.parse("h8");
        int m = Move.of(g7, h8, Move.PROMO_KNIGHT_CAPTURE);
        assertTrue(Move.isPromotion(m));
        assertTrue(Move.isCapture(m));
        assertEquals(PieceType.KNIGHT, Move.promotionType(m));
        assertEquals("g7h8n", Move.toUci(m));

        int q = Move.of(g7, Square.parse("g8"), Move.PROMO_QUEEN);
        assertEquals(PieceType.QUEEN, Move.promotionType(q));
        assertFalse(Move.isCapture(q));
        assertEquals("g7g8q", Move.toUci(q));
    }

    @Test
    void castleAndEnPassantFlags() {
        int castle = Move.of(Square.parse("e1"), Square.parse("g1"), Move.KING_CASTLE);
        assertTrue(Move.isCastle(castle));
        assertFalse(Move.isCapture(castle));

        int ep = Move.of(Square.parse("e5"), Square.parse("d6"), Move.EN_PASSANT);
        assertTrue(Move.isEnPassant(ep));
        assertTrue(Move.isCapture(ep));
    }
}