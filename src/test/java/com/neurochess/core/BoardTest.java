package com.neurochess.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class BoardTest {
    @Test
    void startPositionHasCorrectPieces() {
        Board b = Board.startPosition();
        assertEquals(16, Long.bitCount(b.occupancy(Side.WHITE)));
        assertEquals(16, Long.bitCount(b.occupancy(Side.BLACK)));
        assertEquals(8, Long.bitCount(b.pieces(Side.WHITE, PieceType.PAWN)));
        assertEquals('K', b.pieceCharAt(Square.parse("e1")));
        assertEquals('q', b.pieceCharAt(Square.parse("d8")));
        assertEquals('.', b.pieceCharAt(Square.parse("e4")));
    }

    @Test
    void startPositionState() {
        Board b = Board.startPosition();
        assertEquals(Side.WHITE, b.sideToMove());
        assertEquals(15, b.castlingRights());
        assertEquals(Square.NONE, b.enPassantSquare());
        assertEquals(1, b.fullmoveNumber());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
            "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1",
            "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
            "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1"
    })
    void fenRoundTrip(String fen) {
        assertEquals(fen, Board.fromFen(fen).toFen());
    }

    @Test
    void invalidFenThrows() {
        assertThrows(IllegalArgumentException.class, () -> Board.fromFen("nonsense"));
        assertThrows(IllegalArgumentException.class,
                () -> Board.fromFen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP w KQkq - 0 1"));
        assertThrows(IllegalArgumentException.class,
                () -> Board.fromFen("rnbqkbnr/pppppppp/9/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"));
    }
}