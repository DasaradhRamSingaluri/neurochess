package com.neurochess.ui;

import com.neurochess.core.Board;
import com.neurochess.core.Move;
import com.neurochess.core.MoveGenerator;
import com.neurochess.core.PieceType;
import com.neurochess.core.Side;
import com.neurochess.core.Square;
import com.neurochess.engine.SearchResult;
import com.neurochess.engine.Searcher;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.ComboBox;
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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import com.neurochess.engine.SearchConfig;

public class NeuroChessApp extends Application {

    private static final int SQUARE = 80;
    private static final int BOARD_PX = SQUARE * 8;
    private static final int EVAL_WIDTH = 26;

    private static final Color LIGHT = Color.web("#f0d9b5");
    private static final Color DARK = Color.web("#b58863");
    private static final Color SELECTED = Color.web("#f6f669", 0.75);
    private static final Color LAST_MOVE = Color.web("#cdd26a", 0.65);
    private static final Color CHECK = Color.web("#e53935", 0.70);
    private static final Color HINT = Color.web("#222222", 0.30);

    private static final String MODE_HUMAN = "Human vs Human";
    private static final String MODE_ENGINE = "Human vs Classic engine";
    private static final String[] TIME_LABELS = {"0.5 s", "1 s", "3 s", "5 s"};
    private static final long[] TIME_MS = {500, 1000, 3000, 5000};

    /** Length of the background analysis that drives the evaluation bar in Human vs Human. */
    private static final long ANALYSIS_MS = 600;

    // ---------- game state (touched only on the JavaFX thread) ----------
    private Board board = Board.startPosition();
    private final List<Integer> moveHistory = new ArrayList<>();
    private final int[] legalMoves = new int[MoveGenerator.MAX_MOVES];
    private int legalCount;
    private int selected = Square.NONE;

    // ---------- engine ----------
    //private final Searcher engine = new Searcher();
    private final Searcher engine = new Searcher(SearchConfig.strong(22));
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "neurochess-engine");
        t.setDaemon(true);
        return t;
    });
    private boolean thinking;
    private int searchId;     // bumped whenever a running search becomes irrelevant

    // ---------- widgets ----------
    private final GridPane grid = new GridPane();
    private final Label status = new Label();
    private final Label engineInfo = new Label();
    private final Rectangle evalWhite = new Rectangle(EVAL_WIDTH, BOARD_PX / 2.0);
    private final Label evalLabel = new Label("0.00");
    private final ComboBox<String> modeBox = new ComboBox<>();
    private final ComboBox<String> sideBox = new ComboBox<>();
    private final ComboBox<String> timeBox = new ComboBox<>();
    private final ObservableList<String> moveRows = FXCollections.observableArrayList();
    private final ListView<String> moveList = new ListView<>(moveRows);

    @Override
    public void start(Stage stage) {
        Label title = new Label("NeuroChess");
        title.setStyle("-fx-font-size: 22px; -fx-font-weight: bold;");

        status.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");
        status.setWrapText(true);
        engineInfo.setWrapText(true);

        modeBox.getItems().addAll(MODE_HUMAN, MODE_ENGINE);
        modeBox.setValue(MODE_ENGINE);
        sideBox.getItems().addAll("Play as White", "Play as Black");
        sideBox.setValue("Play as White");
        timeBox.getItems().addAll(TIME_LABELS);
        timeBox.setValue("1 s");
        modeBox.setMaxWidth(Double.MAX_VALUE);
        sideBox.setMaxWidth(Double.MAX_VALUE);
        timeBox.setMaxWidth(Double.MAX_VALUE);
        sideBox.disableProperty().bind(modeBox.valueProperty().isNotEqualTo(MODE_ENGINE));
        timeBox.disableProperty().bind(modeBox.valueProperty().isNotEqualTo(MODE_ENGINE));
        modeBox.setOnAction(e -> newGame());      // handlers are attached after the initial values
        sideBox.setOnAction(e -> newGame());

        Button undo = new Button("Undo");
        undo.setOnAction(e -> undo());
        Button newGame = new Button("New game");
        newGame.setOnAction(e -> newGame());

        moveList.setPrefHeight(260);

        VBox panel = new VBox(10,
                title, status, engineInfo,
                new Label("Mode"), modeBox, sideBox,
                new Label("Engine think time"), timeBox,
                new HBox(8, undo, newGame),
                new Label("Moves"), moveList);
        panel.setPadding(new Insets(12));
        panel.setPrefWidth(260);

        Rectangle evalBg = new Rectangle(EVAL_WIDTH, BOARD_PX, Color.web("#3a3a3a"));
        evalWhite.setFill(Color.web("#f2f2f2"));
        StackPane evalBar = new StackPane(evalBg, evalWhite);
        VBox evalBox = new VBox(4, evalBar, evalLabel);
        evalBox.setAlignment(Pos.TOP_CENTER);
        evalBox.setPadding(new Insets(0, 8, 0, 0));

        BorderPane root = new BorderPane();
        root.setCenter(new HBox(evalBox, grid));
        root.setRight(panel);
        root.setPadding(new Insets(8));

        refresh();

        stage.setTitle("NeuroChess");
        stage.setScene(new Scene(root));
        stage.setResizable(false);
        stage.show();
    }

    @Override
    public void stop() {
        engine.stop();
        executor.shutdownNow();
    }

    // ---------- mode helpers ----------

    private boolean vsEngine() {
        return MODE_ENGINE.equals(modeBox.getValue());
    }

    private Side humanSide() {
        return "Play as Black".equals(sideBox.getValue()) ? Side.BLACK : Side.WHITE;
    }

    private boolean engineToMove() {
        return vsEngine() && board.sideToMove() != humanSide();
    }

    private boolean flipped() {
        return vsEngine() && humanSide() == Side.BLACK;
    }

    // ---------- game flow ----------

    private void onSquareClicked(int sq) {
        if (isGameOver() || thinking || engineToMove()) return;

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
        cancelSearch();                       // any running analysis is about the old position
        board.makeMove(move);
        moveHistory.add(move);
        selected = Square.NONE;
        refresh();
    }

    private void undo() {
        if (moveHistory.isEmpty()) return;
        cancelSearch();
        undoOne();
        if (vsEngine() && engineToMove() && !moveHistory.isEmpty()) undoOne();   // back to the human's turn
        selected = Square.NONE;
        refresh();
    }

    private void undoOne() {
        board.unmakeMove(moveHistory.remove(moveHistory.size() - 1));
    }

    private void newGame() {
        cancelSearch();
        board = Board.startPosition();
        moveHistory.clear();
        selected = Square.NONE;
        executor.submit(engine::newGame);   // runs after any cancelled search ends
        setEval(0, 0.5, "0.00");
        engineInfo.setText("");
        refresh();
    }

    private void cancelSearch() {
        searchId++;
        thinking = false;
        engine.stop();
    }

    private boolean isGameOver() {
        return legalCount == 0
                || board.halfmoveClock() >= 100
                || board.isInsufficientMaterial()
                || board.repetitionCount() >= 2;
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

    // ---------- engine play and analysis ----------

    /** Starts an engine move (when it is the engine's turn) or a short background analysis (Human vs Human). */
    private void maybeStartSearch() {
        if (thinking || isGameOver()) return;
        final boolean engineMove = engineToMove();
        if (!engineMove && vsEngine()) return;        // the human's turn against the engine

        final int id = ++searchId;
        thinking = engineMove;                        // only an engine move blocks the board

        // The search gets its own board (the game replayed from the start), so the UI board is never touched.
        Board searchBoard = Board.startPosition();
        for (int m : moveHistory) searchBoard.makeMove(m);
        final Side mover = searchBoard.sideToMove();
        final long millis = engineMove
                ? TIME_MS[Math.max(0, timeBox.getSelectionModel().getSelectedIndex())]
                : ANALYSIS_MS;

        if (engineMove) status.setText("Engine is thinking...");
        executor.submit(() -> {
            SearchResult result = engine.searchTimed(searchBoard, 30, millis);
            Platform.runLater(() -> onSearchFinished(id, result, mover, engineMove));
        });
    }

    private void onSearchFinished(int id, SearchResult result, Side mover, boolean engineMove) {
        if (id != searchId) return;                   // the game changed while the engine was thinking
        if (engineMove) thinking = false;
        if (result.bestMove() == Searcher.NO_MOVE) return;
        showEval(result, mover);
        if (engineMove) play(result.bestMove());
    }

    /** When the game is over, the bar shows the result instead of an evaluation. */
    private void showGameEndEval() {
        Side stm = board.sideToMove();
        if (legalCount == 0 && board.isInCheck(stm)) {
            boolean whiteWon = stm == Side.BLACK;
            setEval(0, whiteWon ? 1.0 : 0.0, whiteWon ? "1-0" : "0-1");
        } else {
            setEval(0, 0.5, "1/2-1/2");
        }
        engineInfo.setText("");
    }

    private void showEval(SearchResult result, Side mover) {
        int white = mover == Side.WHITE ? result.score() : -result.score();
        double fraction;
        String text;
        if (Math.abs(white) >= Searcher.MATE - 100) {
            fraction = white > 0 ? 1.0 : 0.0;
            int plies = Searcher.MATE - Math.abs(white);
            text = (white > 0 ? "+M" : "-M") + ((plies + 1) / 2);
        } else {
            fraction = 1.0 / (1.0 + Math.exp(-white / 400.0));
            text = String.format(Locale.ROOT, "%+.2f", white / 100.0);
        }
        setEval(white, fraction, text);
        engineInfo.setText(String.format(Locale.ROOT, "Depth %d, eval %s, %,d nodes",
                result.depth(), text, result.nodes()));
    }

    private void setEval(int whiteCp, double whiteFraction, String text) {
        evalWhite.setHeight(BOARD_PX * whiteFraction);
        evalLabel.setText(text);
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
        if (isGameOver()) showGameEndEval();
        maybeStartSearch();
    }

    private void renderBoard() {
        grid.getChildren().clear();
        boolean flip = flipped();
        StackPane.setAlignment(evalWhite, flip ? Pos.TOP_CENTER : Pos.BOTTOM_CENTER);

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
                int file = flip ? 7 - col : col;
                int rank = flip ? row : 7 - row;
                int sq = Square.of(file, rank);
                boolean darkSquare = (file + rank) % 2 == 0;
                StackPane cell = new StackPane();

                Rectangle base = new Rectangle(SQUARE, SQUARE);
                base.setFill(darkSquare ? DARK : LIGHT);
                cell.getChildren().add(base);

                if (sq == lastFrom || sq == lastTo) cell.getChildren().add(overlay(LAST_MOVE));
                if (sq == checkedKing) cell.getChildren().add(overlay(CHECK));
                if (sq == selected) cell.getChildren().add(overlay(SELECTED));

                if (row == 7) {
                    cell.getChildren().add(coordinate(String.valueOf((char) ('a' + file)),
                            Pos.BOTTOM_RIGHT, darkSquare));
                }
                if (col == 0) {
                    cell.getChildren().add(coordinate(String.valueOf(rank + 1),
                            Pos.TOP_LEFT, darkSquare));
                }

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

    private Text coordinate(String label, Pos position, boolean onDarkSquare) {
        Text t = new Text(label);
        t.setFont(Font.font(11));
        t.setFill(onDarkSquare ? LIGHT : DARK);
        t.setMouseTransparent(true);
        StackPane.setAlignment(t, position);
        StackPane.setMargin(t, new Insets(2, 4, 2, 4));
        return t;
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
        text.setMouseTransparent(true);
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
        } else if (board.isInsufficientMaterial()) {
            status.setText("Draw: insufficient material.");
        } else if (board.repetitionCount() >= 2) {
            status.setText("Draw by threefold repetition.");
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