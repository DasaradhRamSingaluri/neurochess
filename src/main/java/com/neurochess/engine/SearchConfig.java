package com.neurochess.engine;

/**
 * Switches for the search features.
 *
 * @param moveOrdering        MVV-LVA ordering (false = generated order, for measurements)
 * @param ttBits              log2 of the transposition table size; 0 disables the table
 * @param quietOrdering       killer moves and history heuristic (ordering only, never changes a score)
 * @param nullMove            null-move pruning (heuristic)
 * @param lateMoveReductions  late move reductions (heuristic)
 * @param checkExtensions     search one extra ply after a checking move (heuristic)
 */
public record SearchConfig(
        boolean moveOrdering,
        int ttBits,
        boolean quietOrdering,
        boolean nullMove,
        boolean lateMoveReductions,
        boolean checkExtensions) {

    /** MVV-LVA ordering only: no table, no quiet-move ordering, no pruning heuristics. */
    public static SearchConfig basic() {
        return new SearchConfig(true, 0, false, false, false, false);
    }

    /** Everything that never changes the score: ordering, killers, history and the table. */
    public static SearchConfig exact(int ttBits) {
        return new SearchConfig(true, ttBits, true, false, false, false);
    }

    /** All features on: the strongest configuration, used by the app. */
    public static SearchConfig strong(int ttBits) {
        return new SearchConfig(true, ttBits, true, true, true, true);
    }
}