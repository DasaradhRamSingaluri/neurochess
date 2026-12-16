package com.neurochess.ui;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

import java.util.HashMap;
import java.util.Map;

/** A tiny 5x7 bitmap font: digits, a-h and a few symbols. */
final class PixelFont {
    private PixelFont() {}

    static final int GLYPH_W = 5;
    static final int GLYPH_H = 7;
    static final String SUPPORTED = "0123456789abcdefgh+-.M/";

    private static final Map<Character, String[]> GLYPHS = new HashMap<>();

    private static void put(char c, String... rows) {
        GLYPHS.put(c, rows);
    }

    static {
        put('0', ".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###.");
        put('1', "..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###.");
        put('2', ".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####");
        put('3', ".###.", "#...#", "....#", "..##.", "....#", "#...#", ".###.");
        put('4', "...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#.");
        put('5', "#####", "#....", "####.", "....#", "....#", "#...#", ".###.");
        put('6', "..##.", ".#...", "#....", "####.", "#...#", "#...#", ".###.");
        put('7', "#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#...");
        put('8', ".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###.");
        put('9', ".###.", "#...#", "#...#", ".####", "....#", "...#.", ".##..");
        put('a', ".....", ".....", ".###.", "....#", ".####", "#...#", ".####");
        put('b', "#....", "#....", "#.##.", "##..#", "#...#", "##..#", "#.##.");
        put('c', ".....", ".....", ".###.", "#....", "#....", "#...#", ".###.");
        put('d', "....#", "....#", ".##.#", "#..##", "#...#", "#..##", ".##.#");
        put('e', ".....", ".....", ".###.", "#...#", "#####", "#....", ".###.");
        put('f', "..##.", ".#..#", ".#...", "###..", ".#...", ".#...", ".#...");
        put('g', ".....", ".####", "#...#", "#...#", ".####", "....#", ".###.");
        put('h', "#....", "#....", "#.##.", "##..#", "#...#", "#...#", "#...#");
        put('+', ".....", "..#..", "..#..", "#####", "..#..", "..#..", ".....");
        put('-', ".....", ".....", ".....", "#####", ".....", ".....", ".....");
        put('.', ".....", ".....", ".....", ".....", ".....", "..##.", "..##.");
        put('M', "#...#", "##.##", "#.#.#", "#.#.#", "#...#", "#...#", "#...#");
        put('/', ".....", "....#", "...#.", "..#..", ".#...", "#....", ".....");
    }

    static String[] glyph(char c) {
        return GLYPHS.get(c);
    }

    static void draw(GraphicsContext g, String text, double x, double y, double scale, Color color) {
        g.setFill(color);
        double cx = x;
        for (char ch : text.toCharArray()) {
            String[] glyph = GLYPHS.get(ch);
            if (glyph != null) {
                for (int row = 0; row < GLYPH_H; row++) {
                    for (int col = 0; col < GLYPH_W; col++) {
                        if (glyph[row].charAt(col) == '#') {
                            g.fillRect(cx + col * scale, y + row * scale, scale, scale);
                        }
                    }
                }
            }
            cx += (GLYPH_W + 1) * scale;
        }
    }
}