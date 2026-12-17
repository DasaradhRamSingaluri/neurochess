package com.neurochess.ui;

import com.neurochess.core.Board;
import com.neurochess.core.Move;
import com.neurochess.core.Square;
import javafx.animation.AnimationTimer;
import javafx.scene.Cursor;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;

import java.util.Arrays;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;

/**
 * The board: a background wall, a frame, tiles, sprites and animations, all coloured by the active Theme.
 * Everything is drawn in DEVICE pixels (the context is scaled by 1/renderScale), so on a display with
 * 125% or 150% scaling the pixel art stays perfectly crisp instead of being resampled.
 */
final class BoardView extends StackPane {

    // ---------- theme values ----------
    private Theme theme;
    private String wallStyle = "brick";
    private final Color[] wall = new Color[4];
    private Color wallLine;
    private Color wallLight;
    private Color wallGlow;
    private Color wallVignette;
    private Color frameBody;
    private Color frameGrainLight;
    private Color frameGrainDark;
    private Color frameOutline;
    private Color frameStripe;
    private Color inlay;
    private Color inlayDark;
    private Color stud;
    private Color studLight;
    private Color studDark;
    private Color studGlow;
    private Color[] lightStone;
    private Color[] darkStone;
    private boolean tileCracks;
    private Color tileInset;
    private Color tileBevelLight;
    private Color tileBevelDark;
    private Color lastTint;
    private Color selectTint;
    private Color selectBorder;
    private Color checkTint;
    private Color checkBorder;
    private Color hintColor;
    private Color hintOutline;
    private Color captureHint;
    private Color hoverColor;
    private Color evalLight;
    private Color evalDark;
    private Color evalMid;
    private Color evalGleam;
    private Color coordColor;
    private Color coordShadow;
    private Color pieceShadow;

    // ---------- layers ----------
    private final Canvas staticLayer = new Canvas();
    private final Canvas dynamicLayer = new Canvas();
    private boolean staticDirty = true;
    private double scale = 1.0;          // device pixels per logical pixel

    // ---------- state pushed in by the app ----------
    private Board board;
    private boolean flipped;
    private int selected = Square.NONE;
    private final boolean[] targets = new boolean[64];
    private final boolean[] captureTargets = new boolean[64];
    private int lastFrom = Square.NONE;
    private int lastTo = Square.NONE;
    private int checkSquare = Square.NONE;
    private double evalFraction = 0.5;
    private int hover = Square.NONE;
    private boolean hoverClickable;

    private IntConsumer onSquareClick = sq -> { };
    private IntPredicate clickable = sq -> false;

    // ---------- geometry, in device pixels ----------
    private double evalX;
    private double evalY;
    private double evalW;
    private double evalH;
    private double troughX;
    private double troughY;
    private double troughW;
    private double troughH;
    private double boardOuterX;
    private double boardOuterY;
    private double boardOuter;
    private double frame;
    private double cell;
    private double inner;
    private double innerX;
    private double innerY;

    // ---------- move animation ----------
    private static final long ANIM_NANOS = 170_000_000L;
    private boolean animating;
    private int animFrom = Square.NONE;
    private int animTo = Square.NONE;
    private char animPiece = '.';
    private long animStartNanos;
    private double animProgress;

    private final AnimationTimer animator = new AnimationTimer() {
        @Override
        public void handle(long now) {
            if (animStartNanos == 0) animStartNanos = now;
            animProgress = (now - animStartNanos) / (double) ANIM_NANOS;
            if (animProgress >= 1.0) stopAnimation();
            redrawDynamic();
        }
    };

    BoardView() {
        staticLayer.setManaged(false);
        dynamicLayer.setManaged(false);
        getChildren().addAll(staticLayer, dynamicLayer);
        setMinSize(0, 0);

        dynamicLayer.setOnMouseClicked(e -> {
            int sq = squareAt(e.getX() * scale, e.getY() * scale);
            if (sq != Square.NONE) onSquareClick.accept(sq);
        });
        dynamicLayer.setOnMouseMoved(e -> updateHover(squareAt(e.getX() * scale, e.getY() * scale)));
        dynamicLayer.setOnMouseExited(e -> updateHover(Square.NONE));

        // Redraw when the window moves to a display with a different scale factor.
        sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null) {
                newScene.windowProperty().addListener((o, oldWindow, window) -> {
                    if (window != null) {
                        window.renderScaleXProperty().addListener(x -> rescale());
                        rescale();
                    }
                });
            }
        });
    }

    private void rescale() {
        staticDirty = true;
        requestLayout();
    }

    private double deviceScale() {
        Scene scene = getScene();
        if (scene == null || scene.getWindow() == null) return 1.0;
        double rs = scene.getWindow().getRenderScaleX();
        return rs > 0 ? rs : 1.0;
    }

    // ---------- API used by the app ----------

    void setTheme(Theme t) {
        theme = t;
        wallStyle = t.text("wall-style");
        for (int i = 0; i < 4; i++) wall[i] = t.color("wall-" + (i + 1));
        wallLine = t.color("wall-line");
        wallLight = t.color("wall-light");
        wallGlow = t.color("wall-glow");
        wallVignette = t.color("wall-vignette");
        frameBody = t.color("frame");
        frameGrainLight = t.color("frame-grain-light");
        frameGrainDark = t.color("frame-grain-dark");
        frameOutline = t.color("frame-outline");
        frameStripe = t.color("frame-stripe");
        inlay = t.color("inlay");
        inlayDark = t.color("inlay-dark");
        stud = t.color("stud");
        studLight = t.color("stud-light");
        studDark = t.color("stud-dark");
        studGlow = t.color("stud-glow");
        double noise = t.number("tile-noise");
        lightStone = shades(t.color("tile-light"), noise);
        darkStone = shades(t.color("tile-dark"), noise);
        tileCracks = t.number("tile-cracks") > 0.5;
        tileInset = t.color("tile-inset");
        tileBevelLight = t.color("tile-bevel-light");
        tileBevelDark = t.color("tile-bevel-dark");
        lastTint = t.color("last-move");
        selectTint = t.color("selected");
        selectBorder = t.color("selected-border");
        checkTint = t.color("check");
        checkBorder = t.color("check-border");
        hintColor = t.color("hint");
        hintOutline = t.color("hint-outline");
        captureHint = t.color("capture-hint");
        hoverColor = t.color("hover");
        evalLight = t.color("eval-light");
        evalDark = t.color("eval-dark");
        evalMid = t.color("eval-mid");
        evalGleam = t.color("eval-gleam");
        coordColor = t.color("coord");
        coordShadow = t.color("coord-shadow");
        pieceShadow = t.color("piece-shadow");
        staticDirty = true;
        redraw();
    }

    private static Color[] shades(Color base, double noise) {
        Color[] result = new Color[8];
        for (int i = 0; i < 8; i++) {
            result[i] = base.deriveColor(0, 1, 1.0 + (i - 3) * 0.02 * noise, 1);
        }
        return result;
    }

    void setOnSquareClick(IntConsumer handler) {
        this.onSquareClick = handler;
    }

    /** Tells the view which squares are worth a hand cursor and hover outline. */
    void setClickablePredicate(IntPredicate predicate) {
        this.clickable = predicate;
    }

    void setEvalFraction(double whiteFraction) {
        this.evalFraction = Math.max(0.0, Math.min(1.0, whiteFraction));
        redraw();
    }

    void setView(Board board, boolean flipped, int selected, int[] moves, int count,
                 int lastFrom, int lastTo, int checkSquare) {
        this.board = board;
        if (this.flipped != flipped) {
            this.flipped = flipped;
            staticDirty = true;
        }
        this.selected = selected;
        this.lastFrom = lastFrom;
        this.lastTo = lastTo;
        this.checkSquare = checkSquare;
        Arrays.fill(targets, false);
        Arrays.fill(captureTargets, false);
        if (selected != Square.NONE) {
            for (int i = 0; i < count; i++) {
                if (Move.from(moves[i]) == selected) {
                    int to = Move.to(moves[i]);
                    targets[to] = true;
                    if (Move.isCapture(moves[i])) captureTargets[to] = true;
                }
            }
        }
        redraw();
    }

    /** Slides `piece` from one square to another (the board already shows the final position). */
    void animate(int from, int to, char piece) {
        animFrom = from;
        animTo = to;
        animPiece = piece;
        animStartNanos = 0;
        animProgress = 0;
        animating = true;
        animator.start();
    }

    void cancelAnimation() {
        if (animating) stopAnimation();
    }

    private void stopAnimation() {
        animating = false;
        animProgress = 1.0;
        animator.stop();
    }

    // ---------- layout and redraw ----------

    @Override
    protected void layoutChildren() {
        double w = Math.max(0, getWidth());
        double h = Math.max(0, getHeight());
        double rs = deviceScale();
        if (rs != scale) {
            scale = rs;
            staticDirty = true;
        }
        if (w != staticLayer.getWidth() || h != staticLayer.getHeight()) {
            staticLayer.setWidth(w);
            staticLayer.setHeight(h);
            dynamicLayer.setWidth(w);
            dynamicLayer.setHeight(h);
            staticDirty = true;
        }
        redraw();
    }

    private void redraw() {
        double w = staticLayer.getWidth() * scale;
        double h = staticLayer.getHeight() * scale;
        if (theme == null || w < 100 || h < 100) return;
        computeGeometry(w, h);
        if (staticDirty) {
            redrawStatic(w, h);
            staticDirty = false;
        }
        redrawDynamic();
    }

    /** All sizes here are in device pixels. */
    private void computeGeometry(double w, double h) {
        double pad = Math.max(8.0, Math.min(w, h) * 0.02);
        evalW = Math.max(18.0, Math.round(Math.min(w, h) * 0.04));
        double gap = Math.max(8.0, pad);
        double availW = w - 2 * pad - evalW - gap;
        double availH = h - 2 * pad;
        double outer = Math.max(120.0, Math.min(availW, availH));

        frame = Math.max(16.0, Math.round(outer * 0.06));
        cell = Math.max(8.0, Math.floor((outer - 2 * frame) / 8));
        inner = cell * 8;
        boardOuter = inner + 2 * frame;

        double groupW = evalW + gap + boardOuter;
        double startX = Math.max(0.0, Math.floor((w - groupW) / 2));
        boardOuterY = Math.max(0.0, Math.floor((h - boardOuter) / 2));
        evalX = startX;
        evalY = boardOuterY;
        evalH = boardOuter;
        boardOuterX = startX + evalW + gap;
        innerX = boardOuterX + frame;
        innerY = boardOuterY + frame;

        double px = Math.max(2.0, Math.round(evalW / 8));
        troughX = evalX + 2 * px;
        troughY = evalY + 2 * px;
        troughW = evalW - 4 * px;
        troughH = evalH - 4 * px;
    }

    // ---------- static layer: wall, frame, tiles, coordinates ----------

    private void redrawStatic(double w, double h) {
        GraphicsContext g = staticLayer.getGraphicsContext2D();
        g.clearRect(0, 0, staticLayer.getWidth(), staticLayer.getHeight());
        g.save();
        try {
            g.scale(1.0 / scale, 1.0 / scale);
            drawWall(g, w, h);
            drawBoardFrame(g);
            drawTiles(g);
            drawCoordinates(g);
            drawEvalCasing(g);
        } finally {
            g.restore();
        }
    }

    private static boolean visible(Color c) {
        return c.getOpacity() > 0.01;
    }

    private void drawWall(GraphicsContext g, double w, double h) {
        if ("grid".equals(wallStyle)) {
            drawGridWall(g, w, h);
        } else {
            drawBrickWall(g, w, h);
        }
        g.setFill(new RadialGradient(0, 0, w / 2, h / 2, Math.max(w, h) * 0.75, false, CycleMethod.NO_CYCLE,
                new Stop(0.0, wallGlow), new Stop(1.0, wallVignette)));
        g.fillRect(0, 0, w, h);
    }

    private void drawBrickWall(GraphicsContext g, double w, double h) {
        double bh = Math.max(16.0, Math.round(cell * 0.4));
        double bw = bh * 2;
        double mortar = Math.max(2.0, Math.round(bh * 0.12));
        int rows = (int) Math.ceil(h / bh);
        for (int row = 0; row < rows; row++) {
            double y = row * bh;
            double offset = (row % 2 == 0) ? 0 : -bw / 2;
            int cols = (int) Math.ceil((w - offset) / bw);
            for (int col = 0; col < cols; col++) {
                double x = Math.floor(offset + col * bw);
                int hs = hash(row, col, 5, 9);
                g.setFill(wall[hs & 3]);
                g.fillRect(x, y, bw, bh);
                g.setFill(wallLight);
                g.fillRect(x, y, bw, Math.max(1.0, Math.floor(mortar / 2)));
                g.setFill(wallLine);
                g.fillRect(x + bw - mortar, y, mortar, bh);
                g.fillRect(x, y + bh - mortar, bw, mortar);
                if (((hs >> 3) & 3) == 0) {                      // an occasional chipped spot
                    g.setFill(Color.rgb(0, 0, 0, 0.25));
                    g.fillRect(x + mortar * (2 + ((hs >> 8) & 7)), y + mortar * (1 + ((hs >> 11) & 3)),
                            mortar * 2, mortar * 2);
                }
            }
        }
    }

    private void drawGridWall(GraphicsContext g, double w, double h) {
        double s = Math.max(24.0, Math.round(cell * 0.55));
        double line = Math.max(1.0, Math.round(s / 16));
        double half = Math.floor(s / 2);
        int rows = (int) Math.ceil(h / s);
        int cols = (int) Math.ceil(w / s);
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                double x = col * s;
                double y = row * s;
                int hs = hash(row, col, 11, 4);
                g.setFill(wall[hs & 3]);
                g.fillRect(x, y, s, s);
                g.setFill(wallLine);
                g.fillRect(x + s - line, y, line, s);
                g.fillRect(x, y + s - line, s, line);
                g.setFill(wallLight);
                g.fillRect(x + s - line * 2, y + s - line * 2, line * 3, line * 3);     // node at the corner
                if (((hs >> 4) & 7) == 0) {                                            // a circuit trace
                    g.setFill(wallLine);
                    g.fillRect(x + half, y + half, half, line);
                    g.fillRect(x + half, y + half, line, half);
                    g.setFill(wallLight);
                    g.fillRect(x + half - line, y + half - line, line * 3, line * 3);
                }
            }
        }
    }

    private void drawBoardFrame(GraphicsContext g) {
        double x = boardOuterX;
        double y = boardOuterY;
        double s = boardOuter;
        double px = Math.max(2.0, Math.round(frame / 9.0));

        g.setFill(Color.rgb(0, 0, 0, 0.5));                      // drop shadow
        g.fillRect(x + px * 2, y + px * 2, s, s);

        g.setFill(frameBody);
        g.fillRect(x, y, s, s);
        grain(g, x, y, s, frame, true, 1);
        grain(g, x, y + s - frame, s, frame, true, 2);
        grain(g, x, y, frame, s, false, 3);
        grain(g, x + s - frame, y, frame, s, false, 4);

        if (visible(frameStripe)) {                               // an optional coloured band
            double inset = Math.max(px * 2, Math.round(frame * 0.38));
            g.setFill(frameStripe);
            ring(g, x + inset, y + inset, s - 2 * inset, Math.max(2.0, Math.round(frame / 9.0)));
        }

        g.setFill(frameOutline);
        ring(g, x, y, s, px);

        g.setFill(frameGrainLight);                               // bevel highlight inside the outline
        g.fillRect(x + px, y + px, s - 2 * px, Math.max(1.0, Math.floor(px / 2)));
        g.fillRect(x + px, y + px, Math.max(1.0, Math.floor(px / 2)), s - 2 * px);

        double line = Math.max(2.0, Math.floor(px / 2));          // inlay around the tiles
        g.setFill(inlayDark);
        g.fillRect(innerX - line * 2, innerY - line * 2, inner + line * 4, inner + line * 4);
        g.setFill(inlay);
        g.fillRect(innerX - line, innerY - line, inner + line * 2, inner + line * 2);

        double size = Math.max(6.0, Math.round(frame * 0.5));     // corner studs
        double off = Math.floor((frame - size) / 2);
        drawStud(g, x + off, y + off, size);
        drawStud(g, x + s - frame + off, y + off, size);
        drawStud(g, x + off, y + s - frame + off, size);
        drawStud(g, x + s - frame + off, y + s - frame + off, size);
    }

    private void ring(GraphicsContext g, double x, double y, double size, double t) {
        g.fillRect(x, y, size, t);
        g.fillRect(x, y + size - t, size, t);
        g.fillRect(x, y, t, size);
        g.fillRect(x + size - t, y, t, size);
    }

    private void drawStud(GraphicsContext g, double x, double y, double size) {
        if (visible(studGlow)) {
            double glow = Math.floor(size * 0.5);
            g.setFill(studGlow);
            g.fillRect(x - glow, y - glow, size + 2 * glow, size + 2 * glow);
        }
        g.setFill(frameOutline);
        g.fillRect(x - 1, y - 1, size + 2, size + 2);
        g.setFill(stud);
        g.fillRect(x, y, size, size);
        double t = Math.max(1.0, Math.floor(size / 4));
        g.setFill(studLight);
        g.fillRect(x, y, t, t);
        g.setFill(studDark);
        g.fillRect(x + size - t, y + size - t, t, t);
    }

    private void grain(GraphicsContext g, double x, double y, double w, double h, boolean horizontal, int seed) {
        double step = Math.max(3.0, Math.round(frame / 7.0));
        double thickness = horizontal ? h : w;
        double length = horizontal ? w : h;
        double line = Math.max(1.0, Math.floor(step / 3));
        int i = 0;
        for (double d = step; d < thickness - step; d += step, i++) {
            int hs = hash(seed, i, 3, 7);
            double len = Math.floor(length * (0.25 + (hs & 7) / 12.0));
            double start = Math.floor(((hs >> 3) & 15) / 16.0 * (length - len));
            g.setFill((hs & 16) == 0 ? frameGrainLight : frameGrainDark);
            if (horizontal) {
                g.fillRect(x + start, y + d, len, line);
            } else {
                g.fillRect(x + d, y + start, line, len);
            }
        }
    }

    private void drawTiles(GraphicsContext g) {
        for (int row = 0; row < 8; row++) {
            for (int col = 0; col < 8; col++) {
                int file = flipped ? 7 - col : col;
                int rank = flipped ? row : 7 - row;
                boolean dark = (file + rank) % 2 == 0;
                drawTile(g, innerX + col * cell, innerY + row * cell, file, rank, dark);
            }
        }
    }

    private void drawTile(GraphicsContext g, double x, double y, int file, int rank, boolean dark) {
        Color[] stone = dark ? darkStone : lightStone;
        final int n = 8;
        double t = cell / n;
        for (int j = 0; j < n; j++) {
            double y0 = Math.floor(y + j * t);
            double y1 = Math.floor(y + (j + 1) * t);
            for (int i = 0; i < n; i++) {
                double x0 = Math.floor(x + i * t);
                double x1 = Math.floor(x + (i + 1) * t);
                g.setFill(stone[hash(file, rank, i, j) & 7]);
                g.fillRect(x0, y0, x1 - x0, y1 - y0);
            }
        }
        double e = Math.max(1.0, Math.round(t / 1.5));            // bevel
        g.setFill(tileBevelLight);
        g.fillRect(x, y, cell, e);
        g.fillRect(x, y, e, cell);
        g.setFill(tileBevelDark);
        g.fillRect(x, y + cell - e, cell, e);
        g.fillRect(x + cell - e, y, e, cell);

        if (visible(tileInset)) {                                  // a thin inner panel line
            g.setFill(tileInset);
            ring(g, x + e * 3, y + e * 3, cell - e * 6, Math.max(1.0, Math.floor(e / 2)));
        }

        if (tileCracks && (hash(file, rank, 31, 17) & 7) == 0) {  // an occasional crack
            g.setFill(Color.rgb(0, 0, 0, 0.28));
            int cx = 2 + (hash(file, rank, 5, 5) & 3);
            for (int k = 0; k < 4; k++) {
                g.fillRect(Math.floor(x + (cx + (k & 1)) * t), Math.floor(y + (2 + k) * t),
                        Math.ceil(t), Math.ceil(t));
            }
        }
    }

    private void drawCoordinates(GraphicsContext g) {
        int px = Math.max(1, (int) (frame * 0.5 / PixelFont.GLYPH_H));
        double glyphW = PixelFont.GLYPH_W * px;
        double glyphH = PixelFont.GLYPH_H * px;

        for (int col = 0; col < 8; col++) {
            int file = flipped ? 7 - col : col;
            String s = String.valueOf((char) ('a' + file));
            double cx = Math.round(innerX + col * cell + (cell - glyphW) / 2);
            double cy = Math.round(boardOuterY + boardOuter - frame + (frame - glyphH) / 2);
            PixelFont.draw(g, s, cx + px, cy + px, px, coordShadow);
            PixelFont.draw(g, s, cx, cy, px, coordColor);
        }
        for (int row = 0; row < 8; row++) {
            int rank = flipped ? row : 7 - row;
            String s = String.valueOf(rank + 1);
            double cx = Math.round(boardOuterX + (frame - glyphW) / 2);
            double cy = Math.round(innerY + row * cell + (cell - glyphH) / 2);
            PixelFont.draw(g, s, cx + px, cy + px, px, coordShadow);
            PixelFont.draw(g, s, cx, cy, px, coordColor);
        }
    }

    private void drawEvalCasing(GraphicsContext g) {
        double px = Math.max(2.0, Math.round(evalW / 8));
        g.setFill(Color.rgb(0, 0, 0, 0.5));
        g.fillRect(evalX + px, evalY + px, evalW, evalH);
        g.setFill(frameOutline);
        g.fillRect(evalX, evalY, evalW, evalH);
        g.setFill(frameBody);
        g.fillRect(evalX + px, evalY + px, evalW - 2 * px, evalH - 2 * px);
        g.setFill(inlayDark);
        g.fillRect(troughX - px, troughY - px, troughW + 2 * px, troughH + 2 * px);
        g.setFill(inlay);
        g.fillRect(troughX - Math.floor(px / 2), troughY - Math.floor(px / 2),
                troughW + 2 * Math.floor(px / 2), troughH + 2 * Math.floor(px / 2));
        g.setFill(evalDark);
        g.fillRect(troughX, troughY, troughW, troughH);
    }

    // ---------- dynamic layer: highlights, pieces, hints, animation ----------

    private void redrawDynamic() {
        if (theme == null || cell <= 0) return;
        GraphicsContext g = dynamicLayer.getGraphicsContext2D();
        g.clearRect(0, 0, dynamicLayer.getWidth(), dynamicLayer.getHeight());
        g.save();
        try {
            g.scale(1.0 / scale, 1.0 / scale);
            g.setImageSmoothing(false);
            paintDynamic(g);
        } finally {
            g.restore();
        }
    }

    private void paintDynamic(GraphicsContext g) {
        drawEvalFill(g);
        if (board == null) return;

        double t = Math.max(2.0, Math.round(cell / 16));

        for (int sq = 0; sq < 64; sq++) {
            double x = squareX(sq);
            double y = squareY(sq);
            if (sq == lastFrom || sq == lastTo) tint(g, x, y, lastTint);
            if (sq == checkSquare) {
                tint(g, x, y, checkTint);
                border(g, x, y, checkBorder, t);
            }
            if (sq == selected) {
                tint(g, x, y, selectTint);
                border(g, x, y, selectBorder, t);
            } else if (sq == hover && hoverClickable) {
                border(g, x, y, hoverColor, Math.max(1.0, Math.floor(t / 2)));
            }
        }

        for (int sq = 0; sq < 64; sq++) {
            char piece = board.pieceCharAt(sq);
            if (piece == '.') continue;
            if (animating && sq == animTo) continue;               // drawn by the animation instead
            drawPiece(g, piece, squareX(sq), squareY(sq), sq == selected);
        }

        if (selected != Square.NONE) {
            for (int sq = 0; sq < 64; sq++) {
                if (!targets[sq]) continue;
                if (captureTargets[sq]) {
                    corners(g, squareX(sq), squareY(sq), t);
                } else {
                    dot(g, squareX(sq), squareY(sq), t);
                }
            }
        }

        if (animating) {
            double p = Math.min(1.0, animProgress);
            double e = 1 - Math.pow(1 - p, 3);                     // ease out
            double x = squareX(animFrom) + (squareX(animTo) - squareX(animFrom)) * e;
            double y = squareY(animFrom) + (squareY(animTo) - squareY(animFrom)) * e
                    - Math.sin(Math.PI * p) * cell * 0.12;          // a little hop
            drawPiece(g, animPiece, x, y, false);
        }
    }

    private void drawEvalFill(GraphicsContext g) {
        g.setFill(evalDark);
        g.fillRect(troughX, troughY, troughW, troughH);
        double lightH = Math.round(troughH * evalFraction);
        g.setFill(evalLight);
        if (flipped) {
            g.fillRect(troughX, troughY, troughW, lightH);                       // White on top
        } else {
            g.fillRect(troughX, troughY + troughH - lightH, troughW, lightH);    // White at the bottom
        }
        g.setFill(evalGleam);
        g.fillRect(troughX, troughY, Math.max(1.0, Math.floor(troughW / 5)), troughH);
        g.setFill(evalMid);
        g.fillRect(troughX, troughY + Math.floor(troughH / 2) - 1, troughW, 2);
    }

    /** Device pixels per sprite pixel: always a whole number, so the art stays razor sharp. */
    private int spritePixel() {
        return Math.max(1, (int) (cell * 0.86 / PixelSprites.SIZE));
    }

    private void drawPiece(GraphicsContext g, char piece, double x, double y, boolean lifted) {
        int pixel = spritePixel();
        double size = PixelSprites.SIZE * pixel;
        double px = Math.round(x + (cell - size) / 2);
        double baseY = Math.round(y + (cell - size) / 2);
        double py = baseY - (lifted ? pixel * 2 : 0);
        g.setFill(pieceShadow);                                     // shadow under the ground row
        g.fillRect(px + 3 * pixel, baseY + 15 * pixel, 10 * pixel, Math.max(1, pixel));
        g.drawImage(PixelSprites.image(piece, pixel, theme), px, py);
    }

    private void tint(GraphicsContext g, double x, double y, Color c) {
        g.setFill(c);
        g.fillRect(x, y, cell, cell);
    }

    private void border(GraphicsContext g, double x, double y, Color c, double t) {
        g.setFill(c);
        ring(g, x, y, cell, t);
    }

    private void dot(GraphicsContext g, double x, double y, double t) {
        double size = Math.max(4.0, Math.round(cell / 5));
        double cx = Math.round(x + (cell - size) / 2);
        double cy = Math.round(y + (cell - size) / 2);
        g.setFill(hintOutline);
        g.fillRect(cx - Math.floor(t / 2), cy - Math.floor(t / 2), size + 2 * Math.floor(t / 2), size + 2 * Math.floor(t / 2));
        g.setFill(hintColor);
        g.fillRect(cx, cy, size, size);
    }

    private void corners(GraphicsContext g, double x, double y, double t) {
        double len = Math.max(6.0, Math.round(cell / 4));
        g.setFill(captureHint);
        g.fillRect(x, y, len, t);
        g.fillRect(x, y, t, len);
        g.fillRect(x + cell - len, y, len, t);
        g.fillRect(x + cell - t, y, t, len);
        g.fillRect(x, y + cell - t, len, t);
        g.fillRect(x, y + cell - len, t, len);
        g.fillRect(x + cell - len, y + cell - t, len, t);
        g.fillRect(x + cell - t, y + cell - len, t, len);
    }

    // ---------- coordinates <-> squares (device pixels) ----------

    private double squareX(int sq) {
        int file = Square.file(sq);
        int col = flipped ? 7 - file : file;
        return innerX + col * cell;
    }

    private double squareY(int sq) {
        int rank = Square.rank(sq);
        int row = flipped ? rank : 7 - rank;
        return innerY + row * cell;
    }

    private int squareAt(double mx, double my) {
        if (cell <= 0) return Square.NONE;
        double dx = mx - innerX;
        double dy = my - innerY;
        if (dx < 0 || dy < 0 || dx >= cell * 8 || dy >= cell * 8) return Square.NONE;
        int col = (int) (dx / cell);
        int row = (int) (dy / cell);
        int file = flipped ? 7 - col : col;
        int rank = flipped ? row : 7 - row;
        return Square.of(file, rank);
    }

    private void updateHover(int sq) {
        boolean canClick = sq != Square.NONE && clickable.test(sq);
        if (sq != hover || canClick != hoverClickable) {
            hover = sq;
            hoverClickable = canClick;
            dynamicLayer.setCursor(canClick ? Cursor.HAND : Cursor.DEFAULT);
            redrawDynamic();
        }
    }

    /** Deterministic pseudo-random number from four ints (used for stone, brick, wood and grid texture). */
    private static int hash(int a, int b, int c, int d) {
        int h = a * 374761393 + b * 668265263 + c * 1274126177 + d * 982451653;
        h = (h ^ (h >>> 13)) * 1274126177;
        return h ^ (h >>> 16);
    }
}