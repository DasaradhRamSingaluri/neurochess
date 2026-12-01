package com.neurochess.ui;

import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.stage.Stage;

public class NeuroChessApp extends Application {

    private static final int SQUARE = 80;
    private static final Color LIGHT = Color.web("#f0d9b5");
    private static final Color DARK = Color.web("#b58863");

    // Temporary display-only start position (replaced by the real Board in Phase 4).
    // Uppercase = white, lowercase = black.
    private static final String[] START = {
            "rnbqkbnr",
            "pppppppp",
            "........",
            "........",
            "........",
            "........",
            "PPPPPPPP",
            "RNBQKBNR"
    };

    @Override
    public void start(Stage stage) {
        BorderPane root = new BorderPane();
        root.setCenter(buildBoard());

        Label status = new Label("NeuroChess | Phase 3 shell | Classic mode");
        status.setPadding(new Insets(8));
        root.setBottom(status);

        stage.setTitle("NeuroChess");
        stage.setScene(new Scene(root));
        stage.setResizable(false);
        stage.show();
    }

    private GridPane buildBoard() {
        GridPane grid = new GridPane();
        for (int row = 0; row < 8; row++) {
            for (int col = 0; col < 8; col++) {
                StackPane cell = new StackPane();
                Rectangle square = new Rectangle(SQUARE, SQUARE);
                square.setFill((row + col) % 2 == 0 ? LIGHT : DARK);
                cell.getChildren().add(square);

                char piece = START[row].charAt(col);
                if (piece != '.') {
                    cell.getChildren().add(pieceText(piece));
                }
                cell.setAlignment(Pos.CENTER);
                grid.add(cell, col, row);
            }
        }
        return grid;
    }

    private Text pieceText(char piece) {
        String glyph = switch (Character.toLowerCase(piece)) {
            case 'k' -> "\u265A";
            case 'q' -> "\u265B";
            case 'r' -> "\u265C";
            case 'b' -> "\u265D";
            case 'n' -> "\u265E";
            default -> "\u265F";
        };
        Text text = new Text(glyph);
        text.setFont(new Font("Segoe UI Symbol", 54));
        boolean white = Character.isUpperCase(piece);
        text.setFill(white ? Color.WHITE : Color.BLACK);
        text.setStroke(Color.BLACK);
        text.setStrokeWidth(white ? 1.2 : 0.3);
        return text;
    }

    public static void main(String[] args) {
        launch(args);
    }
}