package com.neurochess.ui;

import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;

/** A small framed strip that shows the pieces one side has lost. */
final class CapturedPanel extends Canvas {
    private static final String LETTERS = "pnbrq";     // same order as PieceType (without the king)

    private Theme theme;
    private boolean whitePieces = true;
    private int[] missing = new int[5];

    CapturedPanel() {
        super(260, 40);
    }

    void setTheme(Theme theme) {
        this.theme = theme;
        redraw();
    }

    /** missing[t] = how many pieces of type t (pawn, knight, bishop, rook, queen) are gone. */
    void show(boolean whitePieces, int[] missing) {
        this.whitePieces = whitePieces;
        this.missing = missing.clone();
        redraw();
    }

    private void redraw() {
        if (theme == null) return;
        GraphicsContext g = getGraphicsContext2D();
        g.setImageSmoothing(false);
        double w = getWidth();
        double h = getHeight();
        g.setFill(theme.color("eval-dark"));
        g.fillRect(0, 0, w, h);
        g.setFill(theme.color("border-dark"));
        g.fillRect(0, 0, w, 2);
        g.fillRect(0, h - 2, w, 2);
        g.fillRect(0, 0, 2, h);
        g.fillRect(w - 2, 0, 2, h);

        double x = 6;
        for (int t = 4; t >= 0; t--) {                 // queens first, pawns last
            char letter = LETTERS.charAt(t);
            Image image = PixelSprites.image(whitePieces ? Character.toUpperCase(letter) : letter, 2, theme);
            double step = t == 0 ? 12 : 18;
            for (int k = 0; k < missing[t]; k++) {
                g.drawImage(image, x, 4);
                x += step;
            }
        }
    }
}