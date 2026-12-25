package com.neurochess.engine;

import ai.onnxruntime.OrtException;
import com.neurochess.ml.NeuroEvaluatorAdapter;

import java.io.IOException;

public final class MatchNeuralVsClassical {
    private MatchNeuralVsClassical() {}

    public static void main(String[] args) {
        SearchConfig config = SearchConfig.strong(20);
        try (NeuroEvaluatorAdapter neuroEvaluator = new NeuroEvaluatorAdapter()) {
            Match.Result result = Match.play(config, new HandcraftedEvaluator(), config, neuroEvaluator, 1, 500);
            System.out.println("Match result: " + result);
        } catch (IOException | OrtException e) {
            System.err.println("Could not run neural-vs-classical match:");
            e.printStackTrace();
        }
    }
}