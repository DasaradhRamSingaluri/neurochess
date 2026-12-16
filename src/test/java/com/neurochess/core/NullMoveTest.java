package com.neurochess.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NullMoveTest {

    @Test
    void nullMoveFlipsTheSideAndUndoRestoresEverything() {
        Board board = Board.startPosition();
        String fen = board.toFen();
        long hash = board.hash();

        board.makeNullMove();
        assertEquals(Side.BLACK, board.sideToMove());
        assertEquals("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR b KQkq - 0 1", board.toFen());
        assertEquals(Board.fromFen(board.toFen()).hash(), board.hash());

        board.unmakeNullMove();
        assertEquals(fen, board.toFen());
        assertEquals(hash, board.hash());
    }

    @Test
    void nullMoveClearsEnPassantAndKeepsTheHashConsistent() {
        Board board = Board.fromFen("k7/8/8/3pP3/8/8/8/K7 w - d6 0 1");
        long hash = board.hash();

        board.makeNullMove();
        assertEquals("k7/8/8/3pP3/8/8/8/K7 b - - 0 1", board.toFen());
        assertEquals(Board.fromFen(board.toFen()).hash(), board.hash());

        board.unmakeNullMove();
        assertEquals("k7/8/8/3pP3/8/8/8/K7 w - d6 0 1", board.toFen());
        assertEquals(hash, board.hash());
    }

    @Test
    void nullMovesNestedInsideRealMovesUndoCleanly() {
        Board board = Board.startPosition();
        String fen = board.toFen();
        long hash = board.hash();
        int[] moves = new int[MoveGenerator.MAX_MOVES];
        int n = MoveGenerator.generateLegal(board, moves);
        for (int i = 0; i < n; i++) {
            board.makeMove(moves[i]);
            board.makeNullMove();
            board.unmakeNullMove();
            board.unmakeMove(moves[i]);
            assertEquals(fen, board.toFen());
            assertEquals(hash, board.hash());
        }
    }
}