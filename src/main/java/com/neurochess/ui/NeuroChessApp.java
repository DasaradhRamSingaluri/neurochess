package com.neurochess.ui;

import com.neurochess.core.Board;
import com.neurochess.core.Move;
import com.neurochess.core.MoveGenerator;
import com.neurochess.core.PieceType;
import com.neurochess.core.Side;
import com.neurochess.core.Square;
import javafx.application.Application;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.stage.Stage;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public class NeuroChessApp extends Application {

    private static final int SQUARE = 80;
    private static final Color LIGHT = Color.web("#f0d9b5");
    private static final Color DARK = Color.web("#b58863");
    private static final Color SELECTED = Color.web("#f6f669", 0.75);
    private static final Color LAST_MOVE = Color.web("#cdd26a", 0.65);
    private static final Color CHECK = Color.web("#e53935", 0.70);
    private static final Color HINT = Color.web("#222222", 0.30);

    private Board board = Board.startPosition();
    private final List<Integer> moveHistory = new ArrayList<>();
    private final int[] legalMoves = new int[MoveGenerator.MAX_MOVES];
    private int legalCount;
    private int selected = Square.NONE;

    private final GridPane grid = new GridPane();
    private final Label status = new Label();
    private final ObservableList<String> moveRows = FXCollections.observableArrayList();
    private final ListView<String> moveList = new ListView<>(moveRows);

    @Override
    public void start(Stage stage) {
        Label title = new Label("NeuroChess");
        title.setStyle("-fx-font-size: 22px; -fx-font-weight: bold;");

        status.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");
        status.setWrapText(true);

        Label mode = new Label("Mode: Classic (engine coming soon)\nHuman vs human for now");

        Button undo = new Button("Undo");
        undo.setOnAction(e -> undo());
        Button newGame = new Button("New game");
        newGame.setOnAction(e -> newGame());

        moveList.setPrefHeight(380);

        VBox panel = new VBox(10, title, status, mode, new HBox(8, undo, newGame),
                new Label("Moves"), moveList);
        panel.setPadding(new Insets(12));
        panel.setPrefWidth(240);

        BorderPane root = new BorderPane();
        root.setCenter(grid);
        root.setRight(panel);

        refresh();

        stage.setTitle("NeuroChess");
        stage.setScene(new Scene(root));
        stage.setResizable(false);
        stage.show();
    }

    // ---------- game flow ----------

    private void onSquareClicked(int sq) {
        if (isGameOver()) return;

        if (selected != Square.NONE) {
            List<Integer> candidates = movesBetween(selected, sq);
            if (!candidates.isEmpty()) {
                int move = candidates.size() == 1 ? candidates.get(0) : choosePromotion(candidates);
                if (move >= 0) play(move);
                return;
            }
        }

        selected = (ownPieceAt(sq) && hasMovesFrom(sq)) ? sq : Square.NONE;
        renderBoard();
    }

    private void play(int move) {
        board.makeMove(move);
        moveHistory.add(move);
        selected = Square.NONE;
        refresh();
    }

    private void undo() {
        if (moveHistory.isEmpty()) return;
        board.unmakeMove(moveHistory.remove(moveHistory.size() - 1));
        selected = Square.NONE;
        refresh();
    }

    private void newGame() {
        board = Board.startPosition();
        moveHistory.clear();
        selected = Square.NONE;
        refresh();
    }

    private boolean isGameOver() {
        return legalCount == 0 || board.halfmoveClock() >= 100;
    }

    private int choosePromotion(List<Integer> candidates) {
        ChoiceDialog<String> dialog = new ChoiceDialog<>("Queen", "Queen", "Rook", "Bishop", "Knight");
        dialog.setTitle("Promotion");
        dialog.setHeaderText("Promote the pawn to:");
        Optional<String> choice = dialog.showAndWait();
        if (choice.isEmpty()) return -1;
        PieceType type = PieceType.valueOf(choice.get().toUpperCase(Locale.ROOT));
        for (int m : candidates) {
            if (Move.promotionType(m) == type) return m;
        }
        return -1;
    }

    // ---------- legal-move helpers ----------

    private List<Integer> movesBetween(int from, int to) {
        List<Integer> result = new ArrayList<>();
        for (int i = 0; i < legalCount; i++) {
            if (Move.from(legalMoves[i]) == from && Move.to(legalMoves[i]) == to) {
                result.add(legalMoves[i]);
            }
        }
        return result;
    }

    private boolean hasMovesFrom(int from) {
        for (int i = 0; i < legalCount; i++) {
            if (Move.from(legalMoves[i]) == from) return true;
        }
        return false;
    }

    private boolean isLegalTarget(int to) {
        for (int i = 0; i < legalCount; i++) {
            if (Move.from(legalMoves[i]) == selected && Move.to(legalMoves[i]) == to) return true;
        }
        return false;
    }

    private boolean ownPieceAt(int sq) {
        char c = board.pieceCharAt(sq);
        return c != '.' && Character.isUpperCase(c) == (board.sideToMove() == Side.WHITE);
    }

    // ---------- rendering ----------

    private void refresh() {
        legalCount = MoveGenerator.generateLegal(board, legalMoves);
        renderBoard();
        updateStatus();
        updateMoveList();
    }

    private void renderBoard() {
        grid.getChildren().clear();

        int lastFrom = Square.NONE;
        int lastTo = Square.NONE;
        if (!moveHistory.isEmpty()) {
            int last = moveHistory.get(moveHistory.size() - 1);
            lastFrom = Move.from(last);
            lastTo = Move.to(last);
        }
        Side stm = board.sideToMove();
        int checkedKing = board.isInCheck(stm) ? board.kingSquare(stm) : Square.NONE;

        for (int row = 0; row < 8; row++) {
            for (int col = 0; col < 8; col++) {
                int sq = Square.of(col, 7 - row);
                StackPane cell = new StackPane();

                Rectangle base = new Rectangle(SQUARE, SQUARE);
                base.setFill((row + col) % 2 == 0 ? LIGHT : DARK);
                cell.getChildren().add(base);

                if (sq == lastFrom || sq == lastTo) cell.getChildren().add(overlay(LAST_MOVE));
                if (sq == checkedKing) cell.getChildren().add(overlay(CHECK));
                if (sq == selected) cell.getChildren().add(overlay(SELECTED));

                char piece = board.pieceCharAt(sq);
                if (piece != '.') cell.getChildren().add(pieceText(piece));

                if (selected != Square.NONE && isLegalTarget(sq)) {
                    cell.getChildren().add(hint(piece != '.'));
                }

                cell.setAlignment(Pos.CENTER);
                final int clicked = sq;
                cell.setOnMouseClicked(e -> onSquareClicked(clicked));
                grid.add(cell, col, row);
            }
        }
    }

    private Rectangle overlay(Color color) {
        Rectangle r = new Rectangle(SQUARE, SQUARE);
        r.setFill(color);
        return r;
    }

    private Circle hint(boolean capture) {
        Circle c = new Circle(capture ? 36 : 12);
        if (capture) {
            c.setFill(Color.TRANSPARENT);
            c.setStroke(HINT);
            c.setStrokeWidth(6);
        } else {
            c.setFill(HINT);
        }
        c.setMouseTransparent(true);
        return c;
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

    private void updateStatus() {
        Side stm = board.sideToMove();
        if (legalCount == 0) {
            if (board.isInCheck(stm)) {
                status.setText("Checkmate. " + (stm == Side.WHITE ? "Black" : "White") + " wins.");
            } else {
                status.setText("Stalemate. Draw.");
            }
        } else if (board.halfmoveClock() >= 100) {
            status.setText("Draw by the fifty-move rule.");
        } else {
            status.setText((stm == Side.WHITE ? "White" : "Black") + " to move"
                    + (board.isInCheck(stm) ? " (check)" : ""));
        }
    }

    private void updateMoveList() {
        moveRows.clear();
        StringBuilder row = new StringBuilder();
        for (int i = 0; i < moveHistory.size(); i++) {
            String uci = Move.toUci(moveHistory.get(i));
            if (i % 2 == 0) {
                if (i > 0) moveRows.add(row.toString());
                row = new StringBuilder((i / 2 + 1) + ". " + uci);
            } else {
                row.append("   ").append(uci);
            }
        }
        if (row.length() > 0) moveRows.add(row.toString());
        if (!moveRows.isEmpty()) moveList.scrollTo(moveRows.size() - 1);
    }

    public static void main(String[] args) {
        launch(args);
    }
}