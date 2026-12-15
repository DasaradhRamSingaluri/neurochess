package com.neurochess.core;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ZobristTest {

    private static final String[] FENS = {
            Board.START_FEN,
            "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
            "k7/8/8/3pP3/8/8/8/K7 w - d6 0 1",
            "r3k2r/1P6/8/8/8/8/8/4K3 w kq - 0 1",
            "r3k2r/8/8/8/8/8/8/4K3 b kq - 0 1"
    };

    private static void play(Board board, String uci) {
        int[] moves = new int[MoveGenerator.MAX_MOVES];
        int n = MoveGenerator.generateLegal(board, moves);
        for (int i = 0; i < n; i++) {
            if (Move.toUci(moves[i]).equals(uci)) {
                board.makeMove(moves[i]);
                return;
            }
        }
        throw new AssertionError("Illegal move: " + uci);
    }

    @Test
    void samePositionGivesSameHash() {
        assertEquals(Board.startPosition().hash(), Board.fromFen(Board.START_FEN).hash());
    }

    @Test
    void differentPositionsGiveDifferentHashes() {
        Set<Long> seen = new HashSet<>();
        for (String fen : FENS) {
            seen.add(Board.fromFen(fen).hash());
        }
        assertEquals(FENS.length, seen.size());

        Board board = Board.startPosition();
        long before = board.hash();
        play(board, "e2e4");
        assertNotEquals(before, board.hash());
    }

    @Test
    void sideToMoveChangesHash() {
        long white = Board.fromFen("4k3/8/8/8/8/8/8/4K3 w - - 0 1").hash();
        long black = Board.fromFen("4k3/8/8/8/8/8/8/4K3 b - - 0 1").hash();
        assertNotEquals(white, black);
    }

    @Test
    void transpositionsGiveTheSameHash() {
        Board a = Board.startPosition();
        for (String m : new String[] {"g1f3", "g8f6", "b1c3", "b8c6"}) play(a, m);
        Board b = Board.startPosition();
        for (String m : new String[] {"b1c3", "b8c6", "g1f3", "g8f6"}) play(b, m);
        assertEquals(a.toFen(), b.toFen());
        assertEquals(a.hash(), b.hash());
    }

    @Test
    void incrementalHashMatchesHashFromScratch() {
        for (String fen : FENS) {
            Board board = Board.fromFen(fen);
            long start = board.hash();
            int[] first = new int[MoveGenerator.MAX_MOVES];
            int n1 = MoveGenerator.generateLegal(board, first);
            for (int i = 0; i < n1; i++) {
                board.makeMove(first[i]);
                assertEquals(Board.fromFen(board.toFen()).hash(), board.hash(),
                        "after " + Move.toUci(first[i]) + " from " + fen);
                int[] second = new int[MoveGenerator.MAX_MOVES];
                int n2 = MoveGenerator.generateLegal(board, second);
                for (int j = 0; j < n2; j++) {
                    board.makeMove(second[j]);
                    assertEquals(Board.fromFen(board.toFen()).hash(), board.hash(),
                            "after " + Move.toUci(first[i]) + " " + Move.toUci(second[j]));
                    board.unmakeMove(second[j]);
                }
                board.unmakeMove(first[i]);
                assertEquals(start, board.hash(), "unmake must restore the hash");
            }
        }
    }

    @Test
    void castlingAndEnPassantUpdateTheHashCorrectly() {
        Board castle = Board.fromFen("4k3/8/8/8/8/8/8/R3K2R w KQ - 0 1");
        play(castle, "e1g1");
        assertEquals(Board.fromFen(castle.toFen()).hash(), castle.hash());

        Board ep = Board.fromFen("k7/8/8/3pP3/8/8/8/K7 w - d6 0 1");
        play(ep, "e5d6");
        assertEquals(Board.fromFen(ep.toFen()).hash(), ep.hash());
    }
}