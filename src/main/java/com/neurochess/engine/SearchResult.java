package com.neurochess.engine;

/** bestMove is 0 when the side to move has no legal move. */
public record SearchResult(int bestMove, int score, long nodes, int depth) {}