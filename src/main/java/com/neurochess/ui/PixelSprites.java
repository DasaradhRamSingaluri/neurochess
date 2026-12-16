package com.neurochess.ui;

import javafx.scene.image.Image;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;

import java.util.HashMap;
import java.util.Map;

/** Hand-drawn 12x12 pixel-art chess pieces, rendered to cached images at integer scales. */
final class PixelSprites {
    private PixelSprites() {}

    static final int SIZE = 12;

    // '.' transparent, '#' outline, 'o' body, 'h' highlight. The ground line is row 10.
    private static final String[] PAWN = {
            "............",
            "............",
            "....####....",
            "...#oooo#...",
            "...#ohoo#...",
            "...#oooo#...",
            "....####....",
            "....#oo#....",
            "...#oooo#...",
            "..#oooooo#..",
            "..########..",
            "............"
    };
    private static final String[] ROOK = {
            "............",
            "..##.##.##..",
            "..#o#oo#o#..",
            "..########..",
            "...#oooo#...",
            "...#ohoo#...",
            "...#oooo#...",
            "...#oooo#...",
            "..#oooooo#..",
            "..#oooooo#..",
            ".##########.",
            "............"
    };
    private static final String[] KNIGHT = {
            "............",
            "............",
            "....##......",
            "...#oo##....",
            "..#oooooo#..",
            ".#ohoo#ooo#.",
            ".#oooo#ooo#.",
            "..#oo#oooo#.",
            "...##oooo#..",
            "..#oooooo#..",
            ".##########.",
            "............"
    };
    private static final String[] BISHOP = {
            ".....#......",
            ".....##.....",
            "....#oo#....",
            "...#oooo#...",
            "...#ohoo#...",
            "...#ooo##...",
            "....#oo#....",
            "...#oooo#...",
            "..#oooooo#..",
            "..########..",
            ".##########.",
            "............"
    };
    private static final String[] QUEEN = {
            ".#..#..#..#.",
            ".#..#..#..#.",
            ".#oooooooo#.",
            ".#ohoooooo#.",
            "..#oooooo#..",
            "...#oooo#...",
            "...#oooo#...",
            "..#oooooo#..",
            ".#oooooooo#.",
            ".#oooooooo#.",
            ".##########.",
            "............"
    };
    private static final String[] KING = {
            ".....##.....",
            "....####....",
            ".....##.....",
            "...#oooo#...",
            "..#oohooo#..",
            "..#oooooo#..",
            "...#oooo#...",
            "...#oooo#...",
            "..#oooooo#..",
            ".#oooooooo#.",
            ".##########.",
            "............"
    };

    // Palettes: outline, body, highlight, shade
    private static final int[] LIGHT_SIDE = {
            argb("#3a2410"), argb("#efe0b4"), argb("#ffffff"), argb("#c4a965")};
    private static final int[] DARK_SIDE = {
            argb("#12060a"), argb("#7c1d2c"), argb("#d4586a"), argb("#4a0e18")};

    private static final Map<Integer, Image> CACHE = new HashMap<>();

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

    /** Uppercase = the light (white) side, lowercase = the dark (black) side. */
    static Image image(char piece, int scale) {
        boolean light = Character.isUpperCase(piece);
        char type = Character.toLowerCase(piece);
        int key = (light ? 1 : 0) | (type << 1) | (scale << 10);
        return CACHE.computeIfAbsent(key,
                k -> render(rows(type), light ? LIGHT_SIDE : DARK_SIDE, scale));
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

    private static int argb(String hex) {
        Color c = Color.web(hex);
        return 0xFF000000
                | ((int) Math.round(c.getRed() * 255) << 16)
                | ((int) Math.round(c.getGreen() * 255) << 8)
                | (int) Math.round(c.getBlue() * 255);
    }
}