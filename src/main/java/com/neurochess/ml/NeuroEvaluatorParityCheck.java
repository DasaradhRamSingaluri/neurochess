package com.neurochess.ml; // same package

public final class NeuroEvaluatorParityCheck {
    public static void main(String[] args) throws Exception {
        String[] fens = {
                "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
                "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1",
                "rnb1kbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",   // Black has no queen
                "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNB1KBNR w KQkq - 0 1",    // White has no queen
                "4k3/8/8/8/8/8/4Q3/4K3 w - - 0 1",
                "4k3/4q3/8/8/8/8/8/4K3 w - - 0 1"
        };
        // Python: +0.0153, -0.0091, +0.9910, -0.9820
        try (NeuroEvaluator eval = new NeuroEvaluator()) {
            for (String fen : fens) {
                float v = eval.evaluateRaw(fen);
                System.out.printf("%+.4f (~%+d cp)  %s%n", v, NeuroEvaluator.toCentipawns(v), fen);
            }
        }
    }
}