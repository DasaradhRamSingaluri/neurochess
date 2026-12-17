package com.neurochess.ui;

import javafx.scene.paint.Color;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A theme is a CSS file. Its -nc-* declarations (colours, numbers, text) style the side panel through
 * JavaFX looked-up colours AND drive the canvas-drawn board through the values read here.
 * Anything a theme leaves out is taken from the default theme.
 */
final class Theme {
    private static final Pattern TOKEN = Pattern.compile("-nc-([a-z0-9-]+)\\s*:\\s*([^;]+);");

    /** Every colour a theme must provide (directly or through the default theme). */
    static final String[] COLOR_TOKENS = {
            // side panel
            "window-bg", "panel-bg", "border-light", "border-dark", "text", "text-dim", "accent", "title",
            "status-bg", "status-text", "eval-text", "button-bg", "button-text", "button-hover",
            "button-pressed", "field-bg", "field-button", "popup-bg", "popup-hover", "list-bg", "list-alt",
            "list-text", "list-border", "scroll-bg", "scroll-thumb", "dialog-header",
            // board wall, frame, studs
            "wall-1", "wall-2", "wall-3", "wall-4", "wall-line", "wall-light", "wall-glow", "wall-vignette",
            "frame", "frame-grain-light", "frame-grain-dark", "frame-outline", "frame-stripe",
            "inlay", "inlay-dark", "stud", "stud-light", "stud-dark", "stud-glow",
            // tiles
            "tile-light", "tile-dark", "tile-inset", "tile-bevel-light", "tile-bevel-dark",
            // highlights
            "last-move", "selected", "selected-border", "check", "check-border", "hint", "hint-outline",
            "capture-hint", "hover",
            // gauge, coordinates, shadow
            "eval-light", "eval-dark", "eval-mid", "eval-gleam", "coord", "coord-shadow", "piece-shadow",
            // pieces
            "white-outline", "white-body", "white-highlight", "white-shade",
            "black-outline", "black-body", "black-highlight", "black-shade"
    };
    static final String[] NUMBER_TOKENS = {"tile-noise", "tile-cracks"};
    static final String[] TEXT_TOKENS = {"name", "title-text", "subtitle-text", "wall-style"};

    private final String id;
    private final String cssUrl;
    private final Map<String, String> tokens;
    private final Map<String, Color> colorCache = new HashMap<>();

    private Theme(String id, String cssUrl, Map<String, String> tokens) {
        this.id = id;
        this.cssUrl = cssUrl;
        this.tokens = tokens;
    }

    /** Loads /themes/{id}.css from the classpath. */
    static Theme load(String id, Theme defaults) throws IOException {
        String path = "/themes/" + id + ".css";
        URL url = Theme.class.getResource(path);
        if (url == null) throw new IOException("theme file not found: " + path);
        String css;
        try (InputStream in = url.openStream()) {
            css = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        return fromCss(id, url.toExternalForm(), css, defaults);
    }

    /** Builds and validates a theme from CSS text. Throws IllegalArgumentException if a value is unusable. */
    static Theme fromCss(String id, String cssUrl, String css, Theme defaults) {
        Map<String, String> merged = new HashMap<>();
        if (defaults != null) merged.putAll(defaults.tokens);
        merged.putAll(parse(css));
        Theme theme = new Theme(id, cssUrl, merged);
        theme.validate();
        return theme;
    }

    /** Reads every "-nc-name: value;" declaration (comments are ignored, quotes are stripped). */
    static Map<String, String> parse(String css) {
        String stripped = css.replaceAll("(?s)/\\*.*?\\*/", "");
        Map<String, String> result = new HashMap<>();
        Matcher m = TOKEN.matcher(stripped);
        while (m.find()) {
            result.put(m.group(1), unquote(m.group(2).trim()));
        }
        return result;
    }

    private static String unquote(String value) {
        if (value.length() >= 2) {
            char first = value.charAt(0);
            char last = value.charAt(value.length() - 1);
            if ((first == '"' || first == '\'') && last == first) {
                return value.substring(1, value.length() - 1);
            }
        }
        return value;
    }

    private void validate() {
        for (String key : COLOR_TOKENS) color(key);
        for (String key : NUMBER_TOKENS) number(key);
        for (String key : TEXT_TOKENS) text(key);
    }

    String id() {
        return id;
    }

    String name() {
        return text("name");
    }

    String cssUrl() {
        return cssUrl;
    }

    Color color(String key) {
        Color cached = colorCache.get(key);
        if (cached != null) return cached;
        String value = tokens.get(key);
        if (value == null) {
            throw new IllegalArgumentException("theme '" + id + "' has no -nc-" + key);
        }
        Color color;
        try {
            color = Color.web(value);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("theme '" + id + "': -nc-" + key
                    + " is not a plain colour (use #rrggbb or rgba(...)): " + value);
        }
        colorCache.put(key, color);
        return color;
    }

    double number(String key) {
        String value = tokens.get(key);
        if (value == null) {
            throw new IllegalArgumentException("theme '" + id + "' has no -nc-" + key);
        }
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("theme '" + id + "': -nc-" + key + " is not a number: " + value);
        }
    }

    String text(String key) {
        String value = tokens.get(key);
        if (value == null) {
            throw new IllegalArgumentException("theme '" + id + "' has no -nc-" + key);
        }
        return value;
    }

    @Override
    public String toString() {
        return name();
    }
}