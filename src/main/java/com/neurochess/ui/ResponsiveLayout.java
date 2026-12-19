package com.neurochess.ui;

import javafx.geometry.Insets;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;

/**
 * The window layout. On a wide window the board fills the left and the panel sits on the right
 * (its width is a clamped fraction of the window). On a tall or narrow window the panel moves
 * below the board. The base font size scales with the window so the panel stays readable.
 */
final class ResponsiveLayout extends Pane {
    private static final double GAP = 8;

    private final Region board;
    private final Region panel;
    private int appliedFontPx = -1;

    ResponsiveLayout(Region board, Region panel) {
        this.board = board;
        this.panel = panel;
        getChildren().addAll(board, panel);
        setMinSize(0, 0);
    }

    @Override
    protected void layoutChildren() {
        Insets in = getInsets();
        double x = in.getLeft();
        double y = in.getTop();
        double w = getWidth() - in.getLeft() - in.getRight();
        double h = getHeight() - in.getTop() - in.getBottom();
        if (w <= 0 || h <= 0) return;

        if (w >= h * 1.12) {
            // Wide: board on the left, panel on the right.
            double panelW = clamp(w * 0.27, 270, 360);
            board.resizeRelocate(x, y, Math.max(0, w - panelW - GAP), h);
            panel.resizeRelocate(x + w - panelW, y, panelW, h);
        } else {
            // Tall or narrow: board on top, panel below.
            double panelH = Math.min(clamp(h * 0.42, 240, 400), h * 0.55);
            board.resizeRelocate(x, y, w, Math.max(0, h - panelH - GAP));
            panel.resizeRelocate(x, y + h - panelH, w, panelH);
        }

        int fontPx = (int) Math.round(clamp(Math.min(w / 95.0, h / 58.0), 11, 15));
        if (fontPx != appliedFontPx) {
            appliedFontPx = fontPx;
            setStyle("-fx-font-size: " + fontPx + "px;");
        }
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}