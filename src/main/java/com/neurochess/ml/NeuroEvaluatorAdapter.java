package com.neurochess.ml;

import ai.onnxruntime.OrtException;
import com.neurochess.core.Board;
import com.neurochess.engine.Evaluator;

import java.io.IOException;

public final class NeuroEvaluatorAdapter implements Evaluator, AutoCloseable {
    private final NeuroEvaluator neuro;

    public NeuroEvaluatorAdapter() throws IOException, OrtException {
        this.neuro = new NeuroEvaluator();
    }

    @Override
    public int evaluate(Board board) {
        try {
            return neuro.evaluateCp(board.toFen());
        } catch (OrtException e) {
            throw new RuntimeException("Neural evaluation failed", e);
        }
    }

    @Override
    public void close() throws OrtException {
        neuro.close();
    }
}