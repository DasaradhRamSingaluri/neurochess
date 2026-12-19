package com.neurochess.engine;

import com.neurochess.core.Board;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EvaluatorTest {
    private final HandcraftedEvaluator evaluator = new HandcraftedEvaluator();

    @Test
    void startPositionIsBalanced() {
        assertEquals(0, evaluator.evaluate(Board.startPosition()));
    }

    @Test
    void scoreIsRelativeToSideToMove() {
        int white = evaluator.evaluate(Board.fromFen("4k3/8/8/8/8/8/8/3QK3 w - - 0 1"));
        int black = evaluator.evaluate(Board.fromFen("4k3/8/8/8/8/8/8/3QK3 b - - 0 1"));
        assertTrue(white > 800);
        assertEquals(-white, black);
    }

    @Test
    void centralKnightBeatsCornerKnight() {
        int centre = evaluator.evaluate(Board.fromFen("4k3/8/8/8/4N3/8/8/4K3 w - - 0 1"));
        int corner = evaluator.evaluate(Board.fromFen("4k3/8/8/8/8/8/8/N3K3 w - - 0 1"));
        assertTrue(centre > corner);
    }

    @Test
    void mirroredPositionsScoreTheSame() {
        String[] fens = {
                Board.START_FEN,
                "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1",
                "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
                "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1",
                "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1",
                "rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8"
        };
        for (String fen : fens) {
            assertEquals(evaluator.evaluate(Board.fromFen(fen)),
                    evaluator.evaluate(Board.fromFen(mirror(fen))),
                    "mirror of " + fen);
        }
    }

    /** Flips colours and ranks: the mirrored position must score identically for its side to move. */
    private static String mirror(String fen) {
        String[] p = fen.split(" ");
        String[] ranks = p[0].split("/");
        StringBuilder placement = new StringBuilder();
        for (int i = 7; i >= 0; i--) {
            for (char c : ranks[i].toCharArray()) {
                placement.append(Character.isUpperCase(c)
                        ? Character.toLowerCase(c) : Character.toUpperCase(c));
            }
            if (i > 0) placement.append('/');
        }
        String side = p[1].equals("w") ? "b" : "w";
        StringBuilder castling = new StringBuilder();
        for (char c : p[2].toCharArray()) {
            castling.append(Character.isUpperCase(c)
                    ? Character.toLowerCase(c) : Character.toUpperCase(c));
        }
        String ep = p[3].equals("-") ? "-"
                : "" + p[3].charAt(0) + (char) ('0' + 9 - (p[3].charAt(1) - '0'));
        return placement + " " + side + " " + castling + " " + ep + " " + p[4] + " " + p[5];
    }
}