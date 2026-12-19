package com.neurochess.ui;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ThemeTest {

    @Test
    void parserReadsTokensAndIgnoresCommentsAndLookups() {
        String css = "/* -nc-wall-1: #ffffff; */ .root { -nc-wall-1: #123456; -nc-name: \"Test\"; "
                + "-fx-text-fill: -nc-wall-1; }";
        Map<String, String> tokens = Theme.parse(css);
        assertEquals("#123456", tokens.get("wall-1"));
        assertEquals("Test", tokens.get("name"));
        assertEquals(2, tokens.size());
    }

    @Test
    void everyListedThemeLoadsAndHasAllTokens() {
        List<Theme> themes = ThemeManager.loadAll();
        assertTrue(themes.size() >= 2, "dungeon and avengers should both load");
        assertEquals("dungeon", themes.get(0).id());
        for (Theme theme : themes) {
            assertFalse(theme.name().isBlank());
            for (String key : Theme.COLOR_TOKENS) {
                assertNotNull(theme.color(key), theme.id() + " / " + key);
            }
        }
    }

    @Test
    void aThemeOnlyNeedsToOverrideWhatItChanges() throws IOException {
        Theme defaults = Theme.load("dungeon", null);
        Theme mini = Theme.fromCss("mini", "", ".root { -nc-name: \"Mini\"; -nc-wall-1: #ff0000; }", defaults);
        assertEquals("Mini", mini.name());
        assertEquals(255, Math.round(mini.color("wall-1").getRed() * 255));
        assertEquals(defaults.color("tile-light"), mini.color("tile-light"));
    }

    @Test
    void anUnusableColourIsRejectedWithAClearMessage() throws IOException {
        Theme defaults = Theme.load("dungeon", null);
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> Theme.fromCss("bad", "", ".root { -nc-wall-1: banana-split; }", defaults));
        assertTrue(error.getMessage().contains("-nc-wall-1"));
    }
}