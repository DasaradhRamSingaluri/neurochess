package com.neurochess.ml; // change to your package

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.util.List;
import java.util.Map;

/** Neural position evaluator. Scores are from the side to move's point of view. */
public final class NeuroEvaluator implements AutoCloseable {

    private static final String PIECES = "PNBRQK";
    private static final int PLANES = 16;
    private static final int SQUARES = 64;

    private final OrtEnvironment env;
    private final OrtSession session;

    public NeuroEvaluator() throws IOException, OrtException {
        this("/neurochess.onnx");
    }

    public NeuroEvaluator(String resourcePath) throws IOException, OrtException {
        byte[] model;
        try (InputStream in = NeuroEvaluator.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IOException("Model not found on classpath: " + resourcePath);
            }
            model = in.readAllBytes();
        }
        this.env = OrtEnvironment.getEnvironment();
        this.session = env.createSession(model, new OrtSession.SessionOptions());
    }

    /** Encodes a FEN into 16x8x8 planes (flattened), matching the Python encode_fen(). */
    public static float[] encode(String fen) {
        String[] parts = fen.trim().split("\\s+");
        String[] rows = parts[0].split("/");
        boolean whiteToMove = parts[1].equals("w");
        String castling = parts[2];

        float[] x = new float[PLANES * SQUARES];

        for (int r = 0; r < 8; r++) {            // r = 0 is rank 8
            int file = 0;
            for (char ch : rows[r].toCharArray()) {
                if (Character.isDigit(ch)) {
                    file += ch - '0';
                } else {
                    boolean white = Character.isUpperCase(ch);
                    int piece = PIECES.indexOf(Character.toUpperCase(ch));
                    boolean ours = (white == whiteToMove);
                    int plane = (ours ? 0 : 6) + piece;
                    int row = whiteToMove ? r : 7 - r;   // flip ranks for Black
                    x[plane * SQUARES + row * 8 + file] = 1f;
                    file++;
                }
            }
        }

        boolean wk = castling.indexOf('K') >= 0, wq = castling.indexOf('Q') >= 0;
        boolean bk = castling.indexOf('k') >= 0, bq = castling.indexOf('q') >= 0;

        boolean usK = whiteToMove ? wk : bk;
        boolean usQ = whiteToMove ? wq : bq;
        boolean thK = whiteToMove ? bk : wk;
        boolean thQ = whiteToMove ? bq : wq;

        fillPlane(x, 12, usK);
        fillPlane(x, 13, usQ);
        fillPlane(x, 14, thK);
        fillPlane(x, 15, thQ);
        return x;
    }

    private static void fillPlane(float[] x, int plane, boolean on) {
        if (!on) return;
        for (int i = 0; i < SQUARES; i++) x[plane * SQUARES + i] = 1f;
    }

    /** Raw network output in (-1, 1), from the side to move's perspective. */
    public float evaluateRaw(String fen) throws OrtException {
        return evaluateBatchRaw(List.of(fen))[0];
    }

    /** Centipawns from the side to move's perspective. */
    public int evaluateCp(String fen) throws OrtException {
        return toCentipawns(evaluateRaw(fen));
    }

    /** Evaluates many positions in one call (much faster than one at a time). */
    public float[] evaluateBatchRaw(List<String> fens) throws OrtException {
        int n = fens.size();
        float[] data = new float[n * PLANES * SQUARES];
        for (int i = 0; i < n; i++) {
            float[] enc = encode(fens.get(i));
            System.arraycopy(enc, 0, data, i * PLANES * SQUARES, enc.length);
        }

        long[] shape = {n, PLANES, 8, 8};
        try (OnnxTensor input = OnnxTensor.createTensor(env, FloatBuffer.wrap(data), shape);
             OrtSession.Result result = session.run(Map.of("board", input))) {
            return (float[]) result.get(0).getValue();
        }
    }

    public static int toCentipawns(float v) {
        double c = Math.max(-0.999, Math.min(0.999, v));
        return (int) Math.round(400.0 * 0.5 * Math.log((1 + c) / (1 - c)));  // 400 * atanh(c)
    }

    @Override
    public void close() throws OrtException {
        session.close();
    }
}