package com.neurochess.engine;

import java.util.Arrays;

/** Fixed-size hash table of previously searched positions. */
public final class TranspositionTable {
    public static final int EXACT = 0;   // the score is the true value
    public static final int LOWER = 1;   // the true value is at least the score (beta cutoff)
    public static final int UPPER = 2;   // the true value is at most the score (no move raised alpha)

    /** Scores within this distance of MATE are treated as mate scores and adjusted by ply. */
    private static final int MATE_BOUND = Searcher.MATE - 256;

    private final long[] keys;
    private final int[] scores;
    private final int[] moves;
    private final byte[] depths;
    private final byte[] flags;          // 0 = empty slot, otherwise flag + 1
    private final byte[] generations;
    private final int mask;
    private byte generation;

    /** Creates a table with 2^sizeBits entries (sizeBits = 20 is about 19 MB). */
    public TranspositionTable(int sizeBits) {
        if (sizeBits < 1 || sizeBits > 26) {
            throw new IllegalArgumentException("sizeBits must be between 1 and 26");
        }
        int size = 1 << sizeBits;
        keys = new long[size];
        scores = new int[size];
        moves = new int[size];
        depths = new byte[size];
        flags = new byte[size];
        generations = new byte[size];
        mask = size - 1;
    }

    public int size() {
        return keys.length;
    }

    /** Call once at the start of each search so stale entries from older searches can be replaced. */
    public void newSearch() {
        generation++;
    }

    public void clear() {
        Arrays.fill(flags, (byte) 0);
        generation = 0;
    }

    /** Returns the slot holding `key`, or -1 if the position is not stored. */
    public int probe(long key) {
        int i = (int) key & mask;
        return (flags[i] != 0 && keys[i] == key) ? i : -1;
    }

    public int score(int slot) { return scores[slot]; }
    public int move(int slot) { return moves[slot]; }
    public int depth(int slot) { return depths[slot]; }
    public int flag(int slot) { return flags[slot] - 1; }

    public void store(long key, int depth, int score, int flag, int move) {
        int i = (int) key & mask;
        boolean empty = flags[i] == 0;
        boolean sameKey = !empty && keys[i] == key;

        // Keep a deeper entry for a different position if it was stored during this same search.
        if (!empty && !sameKey && generations[i] == generation && depth < depths[i]) {
            return;
        }
        if (sameKey && move == Searcher.NO_MOVE) {
            move = moves[i];             // keep the old best move when the new result has none
        }
        keys[i] = key;
        scores[i] = score;
        moves[i] = move;
        depths[i] = (byte) depth;
        flags[i] = (byte) (flag + 1);
        generations[i] = generation;
    }

    /**
     * Mate scores are relative to the root (MATE - plyOfMate). A stored entry must be relative to
     * its own node, so the node's ply is added when storing and removed when probing.
     */
    static int toTable(int score, int ply) {
        if (score >= MATE_BOUND && score <= Searcher.MATE) return score + ply;
        if (score <= -MATE_BOUND && score >= -Searcher.MATE) return score - ply;
        return score;
    }

    static int fromTable(int score, int ply) {
        if (score >= MATE_BOUND && score <= Searcher.MATE) return score - ply;
        if (score <= -MATE_BOUND && score >= -Searcher.MATE) return score + ply;
        return score;
    }
}