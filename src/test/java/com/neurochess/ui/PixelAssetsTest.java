package com.neurochess.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PixelAssetsTest {

    @Test
    void everySpriteIs12x12AndUsesKnownPixels() {
        for (char type : "pnbrqk".toCharArray()) {
            String[] rows = PixelSprites.rows(type);
            assertEquals(PixelSprites.SIZE, rows.length, "row count of " + type);
            boolean hasOutline = false;
            boolean hasBody = false;
            for (String row : rows) {
                assertEquals(PixelSprites.SIZE, row.length(), "row width of " + type);
                for (char c : row.toCharArray()) {
                    assertTrue(".#oh".indexOf(c) >= 0, "unknown pixel '" + c + "' in " + type);
                }
                hasOutline |= row.indexOf('#') >= 0;
                hasBody |= row.indexOf('o') >= 0;
            }
            assertTrue(hasOutline && hasBody, type + " needs an outline and a body");
        }
    }

    @Test
    void everyGlyphIs5x7() {
        for (char c : PixelFont.SUPPORTED.toCharArray()) {
            String[] glyph = PixelFont.glyph(c);
            assertNotNull(glyph, "missing glyph " + c);
            assertEquals(PixelFont.GLYPH_H, glyph.length, "height of " + c);
            for (String row : glyph) {
                assertEquals(PixelFont.GLYPH_W, row.length(), "width of " + c);
                for (char p : row.toCharArray()) {
                    assertTrue(p == '.' || p == '#', "bad pixel in " + c);
                }
            }
        }
    }
}