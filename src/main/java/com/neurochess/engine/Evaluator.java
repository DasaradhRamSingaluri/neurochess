package com.neurochess.engine;

import com.neurochess.core.Board;

/** Evaluates a position in centipawns from the point of view of the side to move. */
@FunctionalInterface
public interface Evaluator {
    /** Evaluates {@code board} without modifying it. */
    int evaluate(Board board);
}