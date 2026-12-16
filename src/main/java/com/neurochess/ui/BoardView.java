package com.neurochess.ui;

import com.neurochess.core.Board;
import com.neurochess.core.Move;
import com.neurochess.core.Square;
import javafx.animation.AnimationTimer;
import javafx.scene.Cursor;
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

/** The pixel-art board: a dungeon wall, a wooden frame, stone tiles, sprites and animations. */
final class BoardView extends StackPane {

    // ---------- palette ----------
    private static final Color[] WALL = {
            Color.web("#2b2420"), Color.web("#332b26"), Color.web("#262019"), Color.web("#3a312a")};
    private static final Color WALL_LIGHT = Color.web("#4a3f36");
    private static final Color MORTAR = Color.web("#14100d");
    private static final Color WOOD = Color.web("#4a2c16");
    private static final Color WOOD_GRAIN_LIGHT = Color.web("#5e3a1e");
    private static final Color WOOD_GRAIN_DARK = Color.web("#33200f");
    private static final Color WOOD_OUTLINE = Color.web("#1b0e05");
    private static final Color GOLD = Color.web("#e2b93b");
    private static final Color GOLD_LIGHT = Color.web("#fff0a8");
    private static final Color GOLD_DARK = Color.web("#8a6a14");
    private static final Color TROUGH = Color.web("#17100a");
    private static final Color EVAL_LIGHT = Color.web("#f4e6bd");
    private static final Color COORD = Color.web("#f1e2b5");
    private static final Color COORD_SHADOW = Color.web("#1b0e05");
    private static final Color SHADOW = Color.rgb(0, 0, 0, 0.35);
    private static final Color TILE_HIGHLIGHT = Color.rgb(255, 255, 255, 0.18);
    private static final Color TILE_SHADOW = Color.rgb(0, 0, 0, 0.22);
    private static final Color LAST_TINT = Color.rgb(255, 214, 64, 0.35);
    private static final Color SELECT_TINT = Color.rgb(255, 235, 120, 0.45);
    private static final Color CHECK_TINT = Color.rgb(220, 40, 40, 0.55);
    private static final Color CHECK_BORDER = Color.rgb(255, 70, 70);
    private static final Color HINT = Color.rgb(70, 230, 130, 0.95);
    private static final Color HINT_OUTLINE = Color.rgb(8, 60, 30, 0.9);
    private static final Color CAPTURE_HINT = Color.rgb(255, 80, 60, 0.95);
    private static final Color HOVER = Color.rgb(255, 255, 255, 0.6);
    private static final Color[] LIGHT_STONE = shades(Color.web("#cdbb92"));
    private static final Color[] DARK_STONE = shades(Color.web("#7a6446"));

    private static Color[] shades(Color base) {
        Color[] result = new Color[8];
        for (int i = 0; i < 8; i++) {
            result[i] = base.deriveColor(0, 1, 0.94 + 0.02 * i, 1);
        }
        return result;
    }

    // ---------- layers ----------
    private final Canvas staticLayer = new Canvas();
    private final Canvas dynamicLayer = new Canvas();
    private boolean staticDirty = true;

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

    // ---------- geometry (recomputed on every redraw) ----------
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
            int sq = squareAt(e.getX(), e.getY());
            if (sq != Square.NONE) onSquareClick.accept(sq);
        });
        dynamicLayer.setOnMouseMoved(e -> updateHover(squareAt(e.getX(), e.getY())));
        dynamicLayer.setOnMouseExited(e -> updateHover(Square.NONE));
    }

    // ---------- API used by the app ----------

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
        double w = staticLayer.getWidth();
        double h = staticLayer.getHeight();
        if (w < 100 || h < 100) return;
        computeGeometry(w, h);
        if (staticDirty) {
            redrawStatic();
            staticDirty = false;
        }
        redrawDynamic();
    }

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

    private void redrawStatic() {
        GraphicsContext g = staticLayer.getGraphicsContext2D();
        double w = staticLayer.getWidth();
        double h = staticLayer.getHeight();
        g.clearRect(0, 0, w, h);
        drawWall(g, w, h);
        drawBoardFrame(g);
        drawTiles(g);
        drawCoordinates(g);
        drawEvalCasing(g);
    }

    private void drawWall(GraphicsContext g, double w, double h) {
        double bh = Math.max(16.0, Math.round(cell * 0.4));
        double bw = bh * 2;
        double mortar = Math.max(2.0, Math.round(bh * 0.12));
        int rows = (int) Math.ceil(h / bh);
        for (int row = 0; row < rows; row++) {
            double y = row * bh;
            double offset = (row % 2 == 0) ? 0 : -bw / 2;
            int cols = (int) Math.ceil((w - offset) / bw);
            for (int col = 0; col < cols; col++) {
                double x = offset + col * bw;
                int hs = hash(row, col, 5, 9);
                g.setFill(WALL[hs & 3]);
                g.fillRect(x, y, bw, bh);
                g.setFill(WALL_LIGHT);
                g.fillRect(x, y, bw, Math.max(1.0, mortar / 2));
                g.setFill(MORTAR);
                g.fillRect(x + bw - mortar, y, mortar, bh);
                g.fillRect(x, y + bh - mortar, bw, mortar);
                if (((hs >> 3) & 3) == 0) {                      // an occasional chipped spot
                    g.setFill(Color.rgb(0, 0, 0, 0.25));
                    g.fillRect(x + mortar * (2 + ((hs >> 8) & 7)), y + mortar * (1 + ((hs >> 11) & 3)),
                            mortar * 2, mortar * 2);
                }
            }
        }
        // Warm torch glow in the middle, dark vignette at the edges.
        g.setFill(new RadialGradient(0, 0, w / 2, h / 2, Math.max(w, h) * 0.75, false, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.rgb(255, 170, 60, 0.10)),
                new Stop(1.0, Color.rgb(0, 0, 0, 0.62))));
        g.fillRect(0, 0, w, h);
    }

    private void drawBoardFrame(GraphicsContext g) {
        double x = boardOuterX;
        double y = boardOuterY;
        double s = boardOuter;
        double px = Math.max(2.0, Math.round(frame / 9.0));

        g.setFill(Color.rgb(0, 0, 0, 0.5));                      // drop shadow
        g.fillRect(x + px * 2, y + px * 2, s, s);

        g.setFill(WOOD);
        g.fillRect(x, y, s, s);
        grain(g, x, y, s, frame, true, 1);
        grain(g, x, y + s - frame, s, frame, true, 2);
        grain(g, x, y, frame, s, false, 3);
        grain(g, x + s - frame, y, frame, s, false, 4);

        g.setFill(WOOD_OUTLINE);                                  // outline
        g.fillRect(x, y, s, px);
        g.fillRect(x, y + s - px, s, px);
        g.fillRect(x, y, px, s);
        g.fillRect(x + s - px, y, px, s);

        g.setFill(WOOD_GRAIN_LIGHT);                              // bevel highlight inside the outline
        g.fillRect(x + px, y + px, s - 2 * px, Math.max(1.0, px / 2));
        g.fillRect(x + px, y + px, Math.max(1.0, px / 2), s - 2 * px);

        double gold = Math.max(2.0, px / 2.0);                    // gold inlay around the tiles
        g.setFill(GOLD_DARK);
        g.fillRect(innerX - gold * 2, innerY - gold * 2, inner + gold * 4, inner + gold * 4);
        g.setFill(GOLD);
        g.fillRect(innerX - gold, innerY - gold, inner + gold * 2, inner + gold * 2);

        double stud = Math.max(6.0, Math.round(frame * 0.5));     // corner studs
        double off = (frame - stud) / 2;
        drawStud(g, x + off, y + off, stud);
        drawStud(g, x + s - frame + off, y + off, stud);
        drawStud(g, x + off, y + s - frame + off, stud);
        drawStud(g, x + s - frame + off, y + s - frame + off, stud);
    }

    private void drawStud(GraphicsContext g, double x, double y, double size) {
        g.setFill(WOOD_OUTLINE);
        g.fillRect(x - 1, y - 1, size + 2, size + 2);
        g.setFill(GOLD);
        g.fillRect(x, y, size, size);
        double t = Math.max(1.0, Math.floor(size / 4));
        g.setFill(GOLD_LIGHT);
        g.fillRect(x, y, t, t);
        g.setFill(GOLD_DARK);
        g.fillRect(x + size - t, y + size - t, t, t);
    }

    private void grain(GraphicsContext g, double x, double y, double w, double h, boolean horizontal, int seed) {
        double step = Math.max(3.0, Math.round(frame / 7.0));
        double thickness = horizontal ? h : w;
        double length = horizontal ? w : h;
        int i = 0;
        for (double d = step; d < thickness - step; d += step, i++) {
            int hs = hash(seed, i, 3, 7);
            double len = length * (0.25 + (hs & 7) / 12.0);
            double start = ((hs >> 3) & 15) / 16.0 * (length - len);
            g.setFill((hs & 16) == 0 ? WOOD_GRAIN_LIGHT : WOOD_GRAIN_DARK);
            double line = Math.max(1.0, Math.floor(step / 3));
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
        Color[] stone = dark ? DARK_STONE : LIGHT_STONE;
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
        g.setFill(TILE_HIGHLIGHT);
        g.fillRect(x, y, cell, e);
        g.fillRect(x, y, e, cell);
        g.setFill(TILE_SHADOW);
        g.fillRect(x, y + cell - e, cell, e);
        g.fillRect(x + cell - e, y, e, cell);

        if ((hash(file, rank, 31, 17) & 7) == 0) {                 // an occasional crack
            g.setFill(Color.rgb(0, 0, 0, 0.28));
            int cx = 2 + (hash(file, rank, 5, 5) & 3);
            for (int k = 0; k < 4; k++) {
                g.fillRect(Math.floor(x + (cx + (k & 1)) * t), Math.floor(y + (2 + k) * t),
                        Math.ceil(t), Math.ceil(t));
            }
        }
    }

    private void drawCoordinates(GraphicsContext g) {
        int scale = Math.max(1, (int) (frame * 0.5 / PixelFont.GLYPH_H));
        double glyphW = PixelFont.GLYPH_W * scale;
        double glyphH = PixelFont.GLYPH_H * scale;
        double shadow = Math.max(1, scale);

        for (int col = 0; col < 8; col++) {
            int file = flipped ? 7 - col : col;
            String s = String.valueOf((char) ('a' + file));
            double cx = Math.round(innerX + col * cell + (cell - glyphW) / 2);
            double cy = Math.round(boardOuterY + boardOuter - frame + (frame - glyphH) / 2);
            PixelFont.draw(g, s, cx + shadow, cy + shadow, scale, COORD_SHADOW);
            PixelFont.draw(g, s, cx, cy, scale, COORD);
        }
        for (int row = 0; row < 8; row++) {
            int rank = flipped ? row : 7 - row;
            String s = String.valueOf(rank + 1);
            double cx = Math.round(boardOuterX + (frame - glyphW) / 2);
            double cy = Math.round(innerY + row * cell + (cell - glyphH) / 2);
            PixelFont.draw(g, s, cx + shadow, cy + shadow, scale, COORD_SHADOW);
            PixelFont.draw(g, s, cx, cy, scale, COORD);
        }
    }

    private void drawEvalCasing(GraphicsContext g) {
        double px = Math.max(2.0, Math.round(evalW / 8));
        g.setFill(Color.rgb(0, 0, 0, 0.5));
        g.fillRect(evalX + px, evalY + px, evalW, evalH);
        g.setFill(WOOD_OUTLINE);
        g.fillRect(evalX, evalY, evalW, evalH);
        g.setFill(WOOD);
        g.fillRect(evalX + px, evalY + px, evalW - 2 * px, evalH - 2 * px);
        g.setFill(GOLD_DARK);
        g.fillRect(troughX - px, troughY - px, troughW + 2 * px, troughH + 2 * px);
        g.setFill(GOLD);
        g.fillRect(troughX - px / 2, troughY - px / 2, troughW + px, troughH + px);
        g.setFill(TROUGH);
        g.fillRect(troughX, troughY, troughW, troughH);
    }

    // ---------- dynamic layer: highlights, pieces, hints, animation ----------

    private void redrawDynamic() {
        if (cell <= 0) return;
        GraphicsContext g = dynamicLayer.getGraphicsContext2D();
        g.clearRect(0, 0, dynamicLayer.getWidth(), dynamicLayer.getHeight());
        drawEvalFill(g);
        if (board == null) return;

        double t = Math.max(2.0, Math.round(cell / 16));

        for (int sq = 0; sq < 64; sq++) {
            double x = squareX(sq);
            double y = squareY(sq);
            if (sq == lastFrom || sq == lastTo) tint(g, x, y, LAST_TINT);
            if (sq == checkSquare) {
                tint(g, x, y, CHECK_TINT);
                border(g, x, y, CHECK_BORDER, t);
            }
            if (sq == selected) {
                tint(g, x, y, SELECT_TINT);
                border(g, x, y, GOLD, t);
            } else if (sq == hover && hoverClickable) {
                border(g, x, y, HOVER, Math.max(1.0, Math.floor(t / 2)));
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
        g.setFill(TROUGH);
        g.fillRect(troughX, troughY, troughW, troughH);
        double lightH = Math.round(troughH * evalFraction);
        g.setFill(EVAL_LIGHT);
        if (flipped) {
            g.fillRect(troughX, troughY, troughW, lightH);                       // White on top
        } else {
            g.fillRect(troughX, troughY + troughH - lightH, troughW, lightH);    // White at the bottom
        }
        g.setFill(Color.rgb(255, 255, 255, 0.22));
        g.fillRect(troughX, troughY, Math.max(1.0, Math.floor(troughW / 5)), troughH);
        g.setFill(GOLD);
        g.fillRect(troughX, troughY + Math.floor(troughH / 2) - 1, troughW, 2);
    }

    private int spriteScale() {
        return Math.max(1, (int) (cell * 0.86 / PixelSprites.SIZE));
    }

    private void drawPiece(GraphicsContext g, char piece, double x, double y, boolean lifted) {
        int scale = spriteScale();
        double size = PixelSprites.SIZE * scale;
        double px = Math.round(x + (cell - size) / 2);
        double baseY = y + (cell - size) / 2;
        double py = Math.round(baseY - (lifted ? scale * 2 : 0));
        g.setFill(SHADOW);                                          // shadow under the ground row
        g.fillRect(px + 2 * scale, Math.round(baseY + 11 * scale), 8 * scale, Math.max(1, scale));
        g.drawImage(PixelSprites.image(piece, scale), px, py);
    }

    private void tint(GraphicsContext g, double x, double y, Color c) {
        g.setFill(c);
        g.fillRect(x, y, cell, cell);
    }

    private void border(GraphicsContext g, double x, double y, Color c, double t) {
        g.setFill(c);
        g.fillRect(x, y, cell, t);
        g.fillRect(x, y + cell - t, cell, t);
        g.fillRect(x, y, t, cell);
        g.fillRect(x + cell - t, y, t, cell);
    }

    private void dot(GraphicsContext g, double x, double y, double t) {
        double size = Math.max(4.0, Math.round(cell / 5));
        double cx = Math.round(x + (cell - size) / 2);
        double cy = Math.round(y + (cell - size) / 2);
        g.setFill(HINT_OUTLINE);
        g.fillRect(cx - t / 2, cy - t / 2, size + t, size + t);
        g.setFill(HINT);
        g.fillRect(cx, cy, size, size);
    }

    private void corners(GraphicsContext g, double x, double y, double t) {
        double len = Math.max(6.0, Math.round(cell / 4));
        g.setFill(CAPTURE_HINT);
        g.fillRect(x, y, len, t);
        g.fillRect(x, y, t, len);
        g.fillRect(x + cell - len, y, len, t);
        g.fillRect(x + cell - t, y, t, len);
        g.fillRect(x, y + cell - t, len, t);
        g.fillRect(x, y + cell - len, t, len);
        g.fillRect(x + cell - len, y + cell - t, len, t);
        g.fillRect(x + cell - t, y + cell - len, t, len);
    }

    // ---------- coordinates <-> squares ----------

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

    /** Deterministic pseudo-random number from four ints (used for stone, brick and wood texture). */
    private static int hash(int a, int b, int c, int d) {
        int h = a * 374761393 + b * 668265263 + c * 1274126177 + d * 982451653;
        h = (h ^ (h >>> 13)) * 1274126177;
        return h ^ (h >>> 16);
    }
}