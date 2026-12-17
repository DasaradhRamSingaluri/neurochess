package com.neurochess.ui;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Finds and loads the themes listed in /themes/index.txt. */
final class ThemeManager {
    private ThemeManager() {}

    static String baseCssUrl() {
        URL url = ThemeManager.class.getResource("/themes/base.css");
        if (url == null) {
            throw new IllegalStateException("themes/base.css is missing from src/main/resources");
        }
        return url.toExternalForm();
    }

    /** The default theme (dungeon) is always first; the others follow in index.txt order. */
    static List<Theme> loadAll() {
        Theme defaults;
        try {
            defaults = Theme.load("dungeon", null);
        } catch (IOException | IllegalArgumentException e) {
            throw new IllegalStateException("The default theme 'dungeon' could not be loaded: " + e.getMessage(), e);
        }
        List<Theme> themes = new ArrayList<>();
        themes.add(defaults);
        for (String id : readIndex()) {
            if (id.equals("dungeon")) continue;
            try {
                themes.add(Theme.load(id, defaults));
            } catch (IOException | IllegalArgumentException e) {
                System.err.println("Skipping theme '" + id + "': " + e.getMessage());
            }
        }
        return themes;
    }

    private static List<String> readIndex() {
        List<String> ids = new ArrayList<>();
        try (InputStream in = ThemeManager.class.getResourceAsStream("/themes/index.txt")) {
            if (in == null) return ids;
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                String id = line.trim();
                if (!id.isEmpty() && !id.startsWith("#")) ids.add(id);
            }
        } catch (IOException e) {
            System.err.println("Could not read themes/index.txt: " + e.getMessage());
        }
        return ids;
    }
}