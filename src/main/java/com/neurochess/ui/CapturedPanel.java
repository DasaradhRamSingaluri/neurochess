package com.neurochess.ui;

import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.layout.Region;

/** A framed strip showing the pieces one side has lost. Its width is flexible. */
final class CapturedPanel extends Region {
    private static final String LETTERS = "pnbrq";     // same order as PieceType (without the king)

    private final Canvas canvas = new Canvas();
    private Theme theme;
    private boolean whitePieces = true;
    private int[] missing = new int[5];

    CapturedPanel() {
        canvas.setManaged(false);
        getChildren().add(canvas);
        setMinSize(60, 40);
        setPrefSize(260, 40);
        setMaxHeight(40);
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

    @Override
    protected void layoutChildren() {
        canvas.setWidth(getWidth());
        canvas.setHeight(getHeight());
        redraw();
    }

    private double renderScale() {
        Scene scene = getScene();
        if (scene == null || scene.getWindow() == null) return 1.0;
        double rs = scene.getWindow().getRenderScaleX();
        return rs > 0 ? rs : 1.0;
    }

    private void redraw() {
        double w = canvas.getWidth();
        double h = canvas.getHeight();
        if (theme == null || w < 20 || h < 20) return;
        double rs = renderScale();
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.clearRect(0, 0, w, h);
        g.save();
        try {
            g.scale(1.0 / rs, 1.0 / rs);                 // draw in device pixels so the sprites stay sharp
            g.setImageSmoothing(false);
            double dw = Math.round(w * rs);
            double dh = Math.round(h * rs);
            double border = Math.max(2.0, Math.round(2 * rs));

            g.setFill(theme.color("eval-dark"));
            g.fillRect(0, 0, dw, dh);
            g.setFill(theme.color("border-dark"));
            g.fillRect(0, 0, dw, border);
            g.fillRect(0, dh - border, dw, border);
            g.fillRect(0, 0, border, dh);
            g.fillRect(dw - border, 0, border, dh);

            int px = Math.max(2, (int) Math.floor(2.0 * rs));     // device pixels per sprite pixel
            double size = PixelSprites.SIZE * px;
            double margin = Math.round(6 * rs);
            double y = Math.floor((dh - size) / 2);

            double need = 0;                                       // total spacing wanted
            for (int t = 0; t < 5; t++) need += missing[t] * stepFor(t, size);
            double available = dw - 2 * margin - size;
            double factor = (need > available && need > 0) ? available / need : 1.0;

            double x = margin;
            for (int t = 4; t >= 0; t--) {                         // queens first, pawns last
                char letter = LETTERS.charAt(t);
                Image image = PixelSprites.image(whitePieces ? Character.toUpperCase(letter) : letter, px, theme);
                for (int k = 0; k < missing[t]; k++) {
                    g.drawImage(image, Math.round(x), y);
                    x += stepFor(t, size) * factor;
                }
            }
        } finally {
            g.restore();
        }
    }

    private static double stepFor(int type, double size) {
        return size * (type == 0 ? 0.38 : 0.56);
    }
}