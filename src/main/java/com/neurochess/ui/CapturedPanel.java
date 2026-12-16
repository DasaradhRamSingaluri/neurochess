package com.neurochess.ui;

import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;

/** A small framed strip that shows the pieces one side has lost. */
final class CapturedPanel extends Canvas {
    private static final String LETTERS = "pnbrq";     // same order as PieceType (without the king)

    CapturedPanel() {
        super(260, 32);
        show(true, new int[5]);
    }

    /** missing[t] = how many pieces of type t (pawn, knight, bishop, rook, queen) are gone. */
    void show(boolean whitePieces, int[] missing) {
        GraphicsContext g = getGraphicsContext2D();
        double w = getWidth();
        double h = getHeight();
        g.setFill(Color.web("#17100a"));
        g.fillRect(0, 0, w, h);
        g.setFill(Color.web("#7a5a14"));
        g.fillRect(0, 0, w, 2);
        g.fillRect(0, h - 2, w, 2);
        g.fillRect(0, 0, 2, h);
        g.fillRect(w - 2, 0, 2, h);

        double x = 8;
        for (int t = 4; t >= 0; t--) {                 // queens first, pawns last
            char letter = LETTERS.charAt(t);
            Image image = PixelSprites.image(whitePieces ? Character.toUpperCase(letter) : letter, 2);
            double step = t == 0 ? 11 : 15;
            for (int k = 0; k < missing[t]; k++) {
                g.drawImage(image, x, 4);
                x += step;
            }
        }
    }
}