package com.neurochess.engine;

import com.neurochess.core.Board;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EvaluatorInjectionTest {

    @Test
    void searchUsesInjectedEvaluatorForQuiescence() {
        AtomicInteger evaluations = new AtomicInteger();
        Evaluator evaluator = board -> {
            evaluations.incrementAndGet();
            return 123;
        };

        SearchResult result = new Searcher(SearchConfig.basic(), evaluator)
                .search(Board.startPosition(), 1);

        assertEquals(-123, result.score());
        assertTrue(evaluations.get() > 0);
    }

    @Test
    void defaultSearcherUsesHandcraftedEvaluator() {
        SearchResult defaultResult = new Searcher().search(Board.startPosition(), 3);
        SearchResult explicitResult = new Searcher(SearchConfig.exact(20), new HandcraftedEvaluator())
                .search(Board.startPosition(), 3);

        assertEquals(explicitResult, defaultResult);
    }
}