package com.neurochess.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TranspositionTableTest {

    // Two keys that land in the same slot of a small table but are different positions.
    private static final long KEY_A = 5L;
    private static final long KEY_B = 5L + (1L << 40);

    @Test
    void storedEntryCanBeProbed() {
        TranspositionTable tt = new TranspositionTable(10);
        tt.store(12345L, 6, 150, TranspositionTable.EXACT, 777);
        int slot = tt.probe(12345L);
        assertTrue(slot >= 0);
        assertEquals(6, tt.depth(slot));
        assertEquals(150, tt.score(slot));
        assertEquals(TranspositionTable.EXACT, tt.flag(slot));
        assertEquals(777, tt.move(slot));
    }

    @Test
    void missingKeyIsNotFound() {
        TranspositionTable tt = new TranspositionTable(10);
        assertEquals(-1, tt.probe(999L));
    }

    @Test
    void differentKeyInTheSameSlotIsRejected() {
        TranspositionTable tt = new TranspositionTable(4);
        tt.store(KEY_A, 3, 10, TranspositionTable.EXACT, 1);
        assertEquals(-1, tt.probe(KEY_B));
        assertTrue(tt.probe(KEY_A) >= 0);
    }

    @Test
    void deeperEntryIsKeptWithinOneSearch() {
        TranspositionTable tt = new TranspositionTable(4);
        tt.store(KEY_A, 8, 10, TranspositionTable.EXACT, 1);
        tt.store(KEY_B, 2, 20, TranspositionTable.EXACT, 2);
        assertTrue(tt.probe(KEY_A) >= 0);
        assertEquals(-1, tt.probe(KEY_B));
    }

    @Test
    void anEntryFromAnOlderSearchCanBeReplaced() {
        TranspositionTable tt = new TranspositionTable(4);
        tt.store(KEY_A, 8, 10, TranspositionTable.EXACT, 1);
        tt.newSearch();
        tt.store(KEY_B, 2, 20, TranspositionTable.EXACT, 2);
        assertEquals(-1, tt.probe(KEY_A));
        assertTrue(tt.probe(KEY_B) >= 0);
    }

    @Test
    void sameKeyKeepsTheOldMoveWhenTheNewResultHasNone() {
        TranspositionTable tt = new TranspositionTable(10);
        tt.store(KEY_A, 3, 10, TranspositionTable.EXACT, 42);
        tt.store(KEY_A, 4, 12, TranspositionTable.UPPER, Searcher.NO_MOVE);
        int slot = tt.probe(KEY_A);
        assertEquals(42, tt.move(slot));
        assertEquals(4, tt.depth(slot));
        assertEquals(TranspositionTable.UPPER, tt.flag(slot));
    }

    @Test
    void clearEmptiesTheTable() {
        TranspositionTable tt = new TranspositionTable(10);
        tt.store(KEY_A, 3, 10, TranspositionTable.EXACT, 1);
        tt.clear();
        assertEquals(-1, tt.probe(KEY_A));
    }

    @Test
    void mateScoresAreAdjustedByPly() {
        // A mate found at absolute ply 7, stored from a node at ply 3, is "4 plies from that node".
        int stored = TranspositionTable.toTable(Searcher.MATE - 7, 3);
        assertEquals(Searcher.MATE - 4, stored);
        // Read back at a node at ply 5, the same position is a mate at absolute ply 9.
        assertEquals(Searcher.MATE - 9, TranspositionTable.fromTable(stored, 5));

        int losing = -(Searcher.MATE - 7);
        assertEquals(-(Searcher.MATE - 9),
                TranspositionTable.fromTable(TranspositionTable.toTable(losing, 3), 5));

        assertEquals(123, TranspositionTable.fromTable(TranspositionTable.toTable(123, 4), 9));
    }
}