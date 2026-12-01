package com.neurochess.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SquareTest {
    @Test
    void cornersHaveExpectedIndices() {
        assertEquals(0, Square.parse("a1"));
        assertEquals(7, Square.parse("h1"));
        assertEquals(56, Square.parse("a8"));
        assertEquals(63, Square.parse("h8"));
    }

    @Test
    void nameAndParseRoundTrip() {
        for (int sq = 0; sq < 64; sq++) {
            assertEquals(sq, Square.parse(Square.name(sq)));
        }
    }

    @Test
    void fileAndRankAreCorrect() {
        int e4 = Square.parse("e4");
        assertEquals(4, Square.file(e4));
        assertEquals(3, Square.rank(e4));
    }

    @Test
    void invalidSquareThrows() {
        assertThrows(IllegalArgumentException.class, () -> Square.parse("i9"));
        assertThrows(IllegalArgumentException.class, () -> Square.parse("e"));
    }
}