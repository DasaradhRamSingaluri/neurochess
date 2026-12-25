package com.neurochess.engine;

import com.neurochess.core.Board;
import com.neurochess.core.MoveGenerator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SearcherDeadlineTest {
    @Test
    void expiredHardDeadlineReturnsALegalFallbackMove() {
        Board board = Board.startPosition();
        long expiredDeadline = System.nanoTime() - 1;

        SearchResult result = new Searcher(SearchConfig.basic()).searchTimed(
                board, 20, 1_000, expiredDeadline);

        int[] legalMoves = new int[MoveGenerator.MAX_MOVES];
        int count = MoveGenerator.generateLegal(board, legalMoves);
        assertNotEquals(Searcher.NO_MOVE, result.bestMove());
        assertTrue(java.util.Arrays.stream(java.util.Arrays.copyOf(legalMoves, count))
                .anyMatch(move -> move == result.bestMove()));
    }
}