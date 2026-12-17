package com.neurochess.ui;

import javafx.scene.image.Image;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;

import java.util.HashMap;
import java.util.Map;

/** Hand-drawn 16x16 pixel-art chess pieces, recoloured by the active theme and cached per scale. */
final class PixelSprites {
    private PixelSprites() {}

    static final int SIZE = 16;

    // '.' transparent, '#' outline, 'o' body, 'h' highlight. The ground line is row 14.
    private static final String[] PAWN = {
            "................",
            "................",
            "................",
            "......####......",
            ".....#ohoo#.....",
            ".....#oooo#.....",
            ".....#oooo#.....",
            "......####......",
            "......#oo#......",
            ".....#oooo#.....",
            "....#oooooo#....",
            ".....#oooo#.....",
            "....#oooooo#....",
            "...#oooooooo#...",
            "...##########...",
            "................"
    };
    private static final String[] ROOK = {
            "................",
            "..###.####.###..",
            "..#o#.#oo#.#o#..",
            "..#oo######oo#..",
            "..############..",
            "...#oooooooo#...",
            "....#ohoooo#....",
            "....#oooooo#....",
            "....#oooooo#....",
            "....#oooooo#....",
            "....#oooooo#....",
            "...#oooooooo#...",
            "..#oooooooooo#..",
            "..############..",
            ".##############.",
            "................"
    };
    private static final String[] KNIGHT = {
            "................",
            ".......##.......",
            "......#oo#......",
            ".....#oooo##....",
            "....#ohooooo#...",
            "...#oo#oooo#o#..",
            "..#oooooooo#o#..",
            ".#o#ooooooo#o#..",
            ".##oooooooo#o#..",
            "...#ooooooooo#..",
            "....#ooooooo#...",
            "....#ooooooo#...",
            "...#ooooooooo#..",
            "..#oooooooooo#..",
            "..############..",
            "................"
    };
    private static final String[] BISHOP = {
            ".......##.......",
            "......####......",
            ".....#oooo#.....",
            "....#ooohoo#....",
            "....#oooooo#....",
            "....#ooo##oo#...",
            ".....#oooo#.....",
            ".....#oooo#.....",
            "......#oo#......",
            ".....#oooo#.....",
            "....#oooooo#....",
            "...#oooooooo#...",
            "..############..",
            "..#oooooooooo#..",
            ".##############.",
            "................"
    };
    private static final String[] QUEEN = {
            ".##..##..##..##.",
            ".##..##..##..##.",
            ".##############.",
            ".#ohoooooooooo#.",
            "..#oooooooooo#..",
            "...#oooooooo#...",
            "....#oooooo#....",
            "....#oooooo#....",
            "....#oooooo#....",
            "...#oooooooo#...",
            "..#oooooooooo#..",
            "..############..",
            ".#oooooooooooo#.",
            ".#oooooooooooo#.",
            ".##############.",
            "................"
    };
    private static final String[] KING = {
            ".......##.......",
            ".....######.....",
            ".......##.......",
            "...##########...",
            "..#ohoooooooo#..",
            "..#oooooooooo#..",
            "...#oooooooo#...",
            "....#oooooo#....",
            "....#oooooo#....",
            "....#oooooo#....",
            "...#oooooooo#...",
            "..#oooooooooo#..",
            "..############..",
            ".#oooooooooooo#.",
            ".##############.",
            "................"
    };

    private static final Map<String, Image> CACHE = new HashMap<>();

    static String[] rows(char type) {
        return switch (Character.toLowerCase(type)) {
            case 'p' -> PAWN;
            case 'n' -> KNIGHT;
            case 'b' -> BISHOP;
            case 'r' -> ROOK;
            case 'q' -> QUEEN;
            case 'k' -> KING;
            default -> throw new IllegalArgumentException("Unknown piece: " + type);
        };
    }

    /** Uppercase = the light (white) side, lowercase = the dark (black) side. Each pixel becomes scale x scale device pixels. */
    static Image image(char piece, int scale, Theme theme) {
        boolean light = Character.isUpperCase(piece);
        char type = Character.toLowerCase(piece);
        String key = theme.id() + ':' + piece + ':' + scale;
        return CACHE.computeIfAbsent(key, k -> render(rows(type), palette(theme, light), scale));
    }

    private static int[] palette(Theme theme, boolean light) {
        String side = light ? "white-" : "black-";
        return new int[] {
                argb(theme.color(side + "outline")),
                argb(theme.color(side + "body")),
                argb(theme.color(side + "highlight")),
                argb(theme.color(side + "shade"))
        };
    }

    private static Image render(String[] rows, int[] palette, int scale) {
        WritableImage image = new WritableImage(SIZE * scale, SIZE * scale);
        PixelWriter writer = image.getPixelWriter();
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                char c = rows[y].charAt(x);
                if (c == '.') continue;
                int color = switch (c) {
                    case '#' -> palette[0];
                    case 'h' -> palette[2];
                    default -> {
                        // Body pixels next to an outline on the right or below get the darker shade.
                        boolean edgeRight = x + 1 < SIZE && rows[y].charAt(x + 1) == '#';
                        boolean edgeBelow = y + 1 < SIZE && rows[y + 1].charAt(x) == '#';
                        yield (edgeRight || edgeBelow) ? palette[3] : palette[1];
                    }
                };
                for (int dy = 0; dy < scale; dy++) {
                    for (int dx = 0; dx < scale; dx++) {
                        writer.setArgb(x * scale + dx, y * scale + dy, color);
                    }
                }
            }
        }
        return image;
    }

    private static int argb(Color c) {
        return ((int) Math.round(c.getOpacity() * 255) << 24)
                | ((int) Math.round(c.getRed() * 255) << 16)
                | ((int) Math.round(c.getGreen() * 255) << 8)
                | (int) Math.round(c.getBlue() * 255);
    }
}