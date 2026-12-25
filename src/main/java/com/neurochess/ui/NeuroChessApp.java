package com.neurochess.ui;

import com.neurochess.core.Board;
import com.neurochess.core.GameClock;
import com.neurochess.core.Move;
import com.neurochess.core.MoveGenerator;
import com.neurochess.core.PieceType;
import com.neurochess.core.PgnExporter;
import com.neurochess.core.PgnImporter;
import com.neurochess.core.Side;
import com.neurochess.core.Square;
import com.neurochess.engine.Evaluator;
import com.neurochess.engine.HandcraftedEvaluator;
import com.neurochess.engine.SearchConfig;
import com.neurochess.engine.SearchResult;
import com.neurochess.engine.Searcher;
import com.neurochess.ml.NeuroEvaluatorAdapter;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Alert;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.prefs.Preferences;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.stage.FileChooser;
import javafx.stage.Screen;

public class NeuroChessApp extends Application {

    private static final String EVAL = System.getProperty("eval", "hand");

    private static final String MODE_HUMAN = "Human vs Human";
    private static final String MODE_ENGINE = "Human vs Classic engine";
    private static final String MODE_NEURAL = "Human vs Neural engine";
    private static final String[] CLOCK_LABELS = {"5+3", "3+0", "10+0", "Unlimited"};
    private static final long CLOCK_SAFETY_MS = 100;
    private static final long MAX_ENGINE_MOVE_MS = 5_000;
    private static final long UNLIMITED_ENGINE_MOVE_MS = 1_000;

    /** Length of the background analysis that drives the evaluation gauge in Human vs Human. */
    private static final long ANALYSIS_MS = 600;

    private static final int[] START_COUNTS = {8, 2, 2, 2, 1};      // pawn, knight, bishop, rook, queen
    private static final int[] PIECE_VALUES = {1, 3, 3, 5, 9};

    private record TimeControl(long initialMs, long incrementMs) {}

    // ---------- game state (touched only on the JavaFX thread) ----------
    private Board board = Board.startPosition();
    private final GameClock clock = new GameClock();
    private boolean clockEnabled;
    private boolean clockEnded;
    private boolean clockDraw;
    private Side flaggedSide;
    private String gameStartFen = Board.START_FEN;
    private final List<Integer> moveHistory = new ArrayList<>();
    private final int[] legalMoves = new int[MoveGenerator.MAX_MOVES];
    private int legalCount;
    private int selected = Square.NONE;
    private boolean manualFlip;

    // ---------- engine ----------
    private final SearchConfig searchConfig = SearchConfig.strong(22);
    private final Evaluator evaluator = makeEvaluator();
    private final Searcher engine = new Searcher(searchConfig, evaluator);
    private NeuroEvaluatorAdapter neuralEvaluator = evaluator instanceof NeuroEvaluatorAdapter neuro ? neuro : null;
    private volatile Searcher neuralEngine;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "neurochess-engine");
        t.setDaemon(true);
        return t;
    });
    private boolean thinking;
    private int searchId;     // bumped whenever a running search becomes irrelevant

    private static Evaluator makeEvaluator() {
        if ("neuro".equalsIgnoreCase(EVAL)) {
            try {
                return new NeuroEvaluatorAdapter();
            } catch (Exception e) {
                throw new IllegalStateException("Failed to load neural evaluator", e);
            }
        }
        return new HandcraftedEvaluator();
    }

    // ---------- themes ----------
    private final Preferences prefs = Preferences.userNodeForPackage(NeuroChessApp.class);
    private List<Theme> themes;
    private List<String> stylesheets = List.of();

    // ---------- widgets ----------
    private final BoardView boardView = new BoardView();
    private final Label title = new Label();
    private final Label subtitle = new Label();
    private final Label status = new Label();
    private final Label evalLabel = new Label("0.00");
    private final Label engineInfo = new Label();
    private final Label material = new Label("Material: even");
    private final CapturedPanel fallenWhite = new CapturedPanel();
    private final CapturedPanel fallenBlack = new CapturedPanel();
    private final ComboBox<String> modeBox = new ComboBox<>();
    private final ComboBox<String> sideBox = new ComboBox<>();
    private final ComboBox<String> clockBox = new ComboBox<>();
    private final ComboBox<Theme> themeBox = new ComboBox<>();
    private final Label whiteClock = new Label();
    private final Label blackClock = new Label();
    private final HBox clockDisplay = new HBox(8, whiteClock, blackClock);
    private final ObservableList<String> moveRows = FXCollections.observableArrayList();
    private final ListView<String> moveList = new ListView<>(moveRows);

    private Stage stage;
    private Scene scene;
    private Timeline clockTimeline;

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        clockTimeline = new Timeline(new KeyFrame(Duration.millis(100), e -> updateClockDisplay()));
        clockTimeline.setCycleCount(Animation.INDEFINITE);
        themes = ThemeManager.loadAll();

        title.getStyleClass().add("title");
        subtitle.getStyleClass().add("subtitle");
        status.getStyleClass().add("status");
        status.setWrapText(true);
        status.setMinHeight(52);
        status.setMaxWidth(Double.MAX_VALUE);
        evalLabel.getStyleClass().add("eval");
        evalLabel.setMinWidth(Region.USE_PREF_SIZE);
        engineInfo.getStyleClass().add("info");
        engineInfo.setWrapText(true);
        material.getStyleClass().add("info");

        modeBox.getItems().addAll(MODE_HUMAN, MODE_ENGINE, MODE_NEURAL);
        modeBox.setValue(MODE_ENGINE);
        sideBox.getItems().addAll("Play as White", "Play as Black");
        sideBox.setValue("Play as White");
        clockBox.getItems().addAll(CLOCK_LABELS);
        clockBox.setValue("5+3");
        for (ComboBox<?> box : List.of(modeBox, sideBox, clockBox, themeBox)) {
            box.setMaxWidth(Double.MAX_VALUE);
            box.setMinWidth(0);
        }
        sideBox.disableProperty().bind(modeBox.valueProperty().isEqualTo(MODE_HUMAN));
        modeBox.setOnAction(e -> newGame());      // handlers are attached after the initial values
        sideBox.setOnAction(e -> newGame());
        clockBox.setOnAction(e -> newGame());

        whiteClock.getStyleClass().add("clock");
        blackClock.getStyleClass().add("clock");
        for (Label label : List.of(whiteClock, blackClock)) {
            label.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(label, Priority.ALWAYS);
        }

        Theme initial = themes.get(0);
        String saved = prefs.get("theme", initial.id());
        for (Theme t : themes) {
            if (t.id().equals(saved)) initial = t;
        }
        themeBox.getItems().addAll(themes);
        themeBox.setValue(initial);
        themeBox.setOnAction(e -> applyTheme(themeBox.getValue()));

        Button undo = new Button("Undo");
        undo.setOnAction(e -> undo());
        Button newGame = new Button("New game");
        newGame.setOnAction(e -> newGame());
        Button flip = new Button("Flip");
        flip.setOnAction(e -> flipBoard());
        HBox buttons = new HBox(6, undo, newGame, flip);
        for (Button b : List.of(undo, newGame, flip)) {
            b.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(b, Priority.ALWAYS);
        }

        HBox statusRow = new HBox(8, status, evalLabel);
        statusRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(status, Priority.ALWAYS);

        VBox sideField = field("Side", sideBox);
        VBox timeField = field("Time control", clockBox);
        HBox sideAndTime = new HBox(8, sideField, timeField);
        for (VBox f : List.of(sideField, timeField)) {
            f.setPrefWidth(1);                    // equal widths: the row's free space is shared evenly
            HBox.setHgrow(f, Priority.ALWAYS);
        }

        moveList.getStyleClass().add("moves");
        moveList.setMinHeight(110);
        moveList.setPrefHeight(160);
        VBox.setVgrow(moveList, Priority.ALWAYS);

        Button importPgn = new Button("Import PGN");
        importPgn.setOnAction(e -> importPgn());
        Button exportPgn = new Button("Export PGN");
        exportPgn.setOnAction(e -> exportPgn());
        Button exportText = new Button("Save as Text");
        exportText.setOnAction(e -> exportText());
        HBox chronicleHeader = new HBox(8, section("Chronicle"), importPgn, exportPgn, exportText);
        chronicleHeader.setAlignment(Pos.CENTER_LEFT);

        VBox content = new VBox(8,
                title, subtitle, statusRow, engineInfo,
                field("Mode", modeBox), sideAndTime, clockDisplay, field("Theme", themeBox),
                buttons, material,
                section("Fallen (White)"), fallenWhite,
                section("Fallen (Black)"), fallenBlack,
                chronicleHeader, moveList);
        content.getStyleClass().add("panel-content");

        // The panel scrolls when the window is too small; when there is spare height the move list grows.
        ScrollPane scroll = new ScrollPane(content);
        scroll.getStyleClass().add("panel-frame");
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);

        boardView.setOnSquareClick(this::onSquareClicked);
        boardView.setClickablePredicate(this::isClickable);

        ResponsiveLayout layout = new ResponsiveLayout(boardView, scroll);
        layout.getStyleClass().add("root-pane");
        layout.setPadding(new Insets(8));

        scene = new Scene(layout);
        scene.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.F11) {
                stage.setFullScreen(!stage.isFullScreen());
            } else if (e.isControlDown() && e.getCode() == KeyCode.Z) {
                undo();
            } else if (e.isControlDown() && e.getCode() == KeyCode.N) {
                newGame();
            } else if (e.isControlDown() && e.getCode() == KeyCode.F) {
                flipBoard();
            }
        });

        applyTheme(initial);
        resetClock(Side.WHITE);
        refresh();

        // Size the window from the usable screen area (excludes the taskbar), so it always fits.
        Rectangle2D screen = Screen.getPrimary().getVisualBounds();
        double width = Math.min(1280, screen.getWidth() * 0.94);
        double height = Math.min(860, screen.getHeight() * 0.94);
        stage.setTitle("NeuroChess");
        stage.setMinWidth(Math.min(720, screen.getWidth() * 0.7));
        stage.setMinHeight(Math.min(520, screen.getHeight() * 0.7));
        stage.setWidth(width);
        stage.setHeight(height);
        stage.setX(screen.getMinX() + (screen.getWidth() - width) / 2);
        stage.setY(screen.getMinY() + (screen.getHeight() - height) / 2);
        stage.setResizable(true);                 // enables the minimize and maximize buttons
        stage.setFullScreenExitHint("Press Esc to leave fullscreen");
        stage.setScene(scene);
        stage.show();
        clockTimeline.play();
    }

    @Override
    public void stop() {
        if (clockTimeline != null) clockTimeline.stop();
        clock.pause();
        engine.stop();
        Searcher neural = neuralEngine;
        if (neural != null && neural != engine) neural.stop();
        executor.shutdownNow();
        if (evaluator instanceof AutoCloseable c) {
            try { c.close(); } catch (Exception ignored) {}
        }
        if (neuralEvaluator != null && neuralEvaluator != evaluator) {
            try { neuralEvaluator.close(); } catch (Exception ignored) {}
        }
    }

    private Label section(String text) {
        Label label = new Label(text.toUpperCase(Locale.ROOT));
        label.getStyleClass().add("section");
        return label;
    }

    /** A small caption above a control. */
    private VBox field(String caption, Region control) {
        return new VBox(2, section(caption), control);
    }

    private TimeControl selectedTimeControl() {
        return switch (clockBox.getValue()) {
            case "3+0" -> new TimeControl(180_000, 0);
            case "10+0" -> new TimeControl(600_000, 0);
            case "Unlimited" -> new TimeControl(0, 0);
            default -> new TimeControl(300_000, 3_000);
        };
    }

    private void resetClock(Side firstSide) {
        TimeControl control = selectedTimeControl();
        clock.reset(control.initialMs(), control.incrementMs(), 0);
        clockEnabled = clock.isEnabled();
        clockEnded = false;
        clockDraw = false;
        flaggedSide = null;
        clock.start(firstSide);
        updateClockDisplay();
    }

    private void updateClockDisplay() {
        clockDisplay.setVisible(clockEnabled);
        clockDisplay.setManaged(clockEnabled);
        if (!clockEnabled) return;

        checkClockFlag();
        whiteClock.setText("White " + formatClock(clock.remaining(Side.WHITE)));
        blackClock.setText("Black " + formatClock(clock.remaining(Side.BLACK)));
        whiteClock.getStyleClass().remove("clock-active");
        blackClock.getStyleClass().remove("clock-active");
        if (!clockEnded && clock.isRunning()) {
            Label active = clock.sideToMove() == Side.WHITE ? whiteClock : blackClock;
            active.getStyleClass().add("clock-active");
        }
    }

    private boolean checkClockFlag() {
        if (!clockEnabled || clockEnded) return clockEnded;
        Side flagged = clock.sideToMove();
        if (flagged == null || !clock.isFlagged(flagged)) return false;

        clock.pause();
        clockEnded = true;
        flaggedSide = flagged;
        clockDraw = clock.isDrawOnFlag(board);
        cancelSearch();
        updateStatus();
        showGameEndEval();
        return true;
    }

    private String formatClock(long remainingMs) {
        if (remainingMs <= 0) return "00:00";
        if (remainingMs < 20_000) {
            long tenths = remainingMs / 100;
            long seconds = tenths / 10;
            return String.format(Locale.ROOT, "%02d:%02d.%d", seconds / 60, seconds % 60, tenths % 10);
        }
        long seconds = (remainingMs + 999) / 1_000;
        return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }

    // ---------- themes ----------

    private void applyTheme(Theme theme) {
        if (theme == null) return;
        List<String> sheets = new ArrayList<>();
        sheets.add(ThemeManager.baseCssUrl());
        sheets.add(themes.get(0).cssUrl());                 // the default theme fills in whatever a theme leaves out
        if (theme != themes.get(0)) sheets.add(theme.cssUrl());
        stylesheets = sheets;
        scene.getStylesheets().setAll(sheets);

        title.setText(theme.text("title-text"));
        subtitle.setText(theme.text("subtitle-text"));
        boardView.setTheme(theme);
        fallenWhite.setTheme(theme);
        fallenBlack.setTheme(theme);
        prefs.put("theme", theme.id());
    }

    // ---------- mode helpers ----------

    private boolean vsEngine() {
        return MODE_ENGINE.equals(modeBox.getValue()) || MODE_NEURAL.equals(modeBox.getValue());
    }

    private Searcher selectedEngine() {
        if (!MODE_NEURAL.equals(modeBox.getValue()) || evaluator instanceof NeuroEvaluatorAdapter) return engine;
        if (neuralEngine == null) {
            try {
                neuralEvaluator = new NeuroEvaluatorAdapter();
                neuralEngine = new Searcher(searchConfig, neuralEvaluator);
            } catch (Exception e) {
                throw new IllegalStateException("Failed to load neural evaluator", e);
            }
        }
        return neuralEngine;
    }

    private Side humanSide() {
        return "Play as Black".equals(sideBox.getValue()) ? Side.BLACK : Side.WHITE;
    }

    private boolean engineToMove() {
        return vsEngine() && board.sideToMove() != humanSide();
    }

    private boolean flipped() {
        boolean automatic = vsEngine() && humanSide() == Side.BLACK;
        return automatic != manualFlip;
    }

    private void flipBoard() {
        manualFlip = !manualFlip;
        selected = Square.NONE;
        updateBoardView();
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
        updateBoardView();
    }

    private boolean isClickable(int sq) {
        if (isGameOver() || thinking || engineToMove()) return false;
        if (selected != Square.NONE && isLegalTarget(sq)) return true;
        return ownPieceAt(sq) && hasMovesFrom(sq);
    }

    private void play(int move) {
        if (isGameOver()) return;
        Side mover = board.sideToMove();
        cancelSearch();                       // any running analysis is about the old position
        if (clockEnabled) {
            clock.pause();
            if (clock.isFlagged(mover)) {
                checkClockFlag();
                updateClockDisplay();
                return;
            }
            clock.switchTurn();
            if (clock.isFlagged(mover)) {
                checkClockFlag();
                updateClockDisplay();
                return;
            }
        }
        int from = Move.from(move);
        int to = Move.to(move);
        board.makeMove(move);
        moveHistory.add(move);
        selected = Square.NONE;
        boardView.animate(from, to, board.pieceCharAt(to));
        refresh();
    }

    private void undo() {
        if (moveHistory.isEmpty()) return;
        cancelSearch();
        boardView.cancelAnimation();
        undoOne();
        if (vsEngine() && engineToMove() && !moveHistory.isEmpty()) undoOne();   // back to the human's turn
        selected = Square.NONE;
        resetClock(board.sideToMove());
        refresh();
    }

    private void undoOne() {
        board.unmakeMove(moveHistory.remove(moveHistory.size() - 1));
    }

    private void newGame() {
        cancelSearch();
        boardView.cancelAnimation();
        gameStartFen = Board.START_FEN;
        board = Board.startPosition();
        moveHistory.clear();
        selected = Square.NONE;
        manualFlip = false;
        resetClock(Side.WHITE);
        executor.submit(() -> {
            engine.newGame();
            Searcher neural = neuralEngine;
            if (neural != null && neural != engine) neural.newGame();
        });                                  // runs after any cancelled search ends
        setEval(0, 0.5, "0.00");
        engineInfo.setText("");
        refresh();
    }

    private void importPgn() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Import PGN game");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PGN files", "*.pgn", "*.PGN"));
        File file = chooser.showOpenDialog(stage);
        if (file == null) return;

        try {
            PgnImporter.Game game = PgnImporter.parse(Files.readString(file.toPath()));
            Board importedBoard = Board.fromFen(game.startingFen());
            for (int move : game.moves()) importedBoard.makeMove(move);

            if (vsEngine()) modeBox.setValue(MODE_HUMAN);
            cancelSearch();
            boardView.cancelAnimation();
            gameStartFen = game.startingFen();
            board = importedBoard;
            moveHistory.clear();
            moveHistory.addAll(game.moves());
            selected = Square.NONE;
            manualFlip = false;
            resetClock(board.sideToMove());
            executor.submit(() -> {
                engine.newGame();
                Searcher neural = neuralEngine;
                if (neural != null && neural != engine) neural.newGame();
            });
            setEval(0, 0.5, "0.00");
            engineInfo.setText("");
            refresh();
        } catch (IOException | RuntimeException ex) {
            showFileError("Import failed", "PGN", ex);
        }
    }

    private void exportPgn() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export PGN game");
        chooser.setInitialFileName("neurochess-game.pgn");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PGN files", "*.pgn", "*.PGN"));
        File file = chooser.showSaveDialog(stage);
        if (file == null) return;
        if (!file.getName().toLowerCase(Locale.ROOT).endsWith(".pgn")) {
            file = new File(file.getParentFile(), file.getName() + ".pgn");
        }

        try {
            Files.writeString(file.toPath(), PgnExporter.export(gameStartFen, moveHistory, gameResult()));
        } catch (IOException | RuntimeException ex) {
            showFileError("Export failed", "PGN", ex);
        }
    }

    private void exportText() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save game as text");
        chooser.setInitialFileName("neurochess-game.txt");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Text files", "*.txt", "*.TXT"));
        File file = chooser.showSaveDialog(stage);
        if (file == null) return;
        if (!file.getName().toLowerCase(Locale.ROOT).endsWith(".txt")) {
            file = new File(file.getParentFile(), file.getName() + ".txt");
        }

        StringBuilder text = new StringBuilder("NeuroChess Game\n");
        if (!Board.START_FEN.equals(gameStartFen)) {
            text.append("Starting position (FEN): ").append(gameStartFen).append('\n');
        }
        text.append("\nMoves:\n");
        for (String row : moveRows) text.append(row).append('\n');
        text.append("Result: ").append(gameResult()).append('\n');

        try {
            Files.writeString(file.toPath(), text);
        } catch (IOException | RuntimeException ex) {
            showFileError("Export failed", "text", ex);
        }
    }

    private String gameResult() {
        if (clockEnded) {
            if (clockDraw) return "1/2-1/2";
            return flaggedSide == Side.WHITE ? "0-1" : "1-0";
        }
        if (legalCount == 0) {
            if (board.isInCheck(board.sideToMove())) {
                return board.sideToMove() == Side.WHITE ? "0-1" : "1-0";
            }
            return "1/2-1/2";
        }
        if (board.halfmoveClock() >= 100 || board.isInsufficientMaterial() || board.repetitionCount() >= 2) {
            return "1/2-1/2";
        }
        return "*";
    }

    private void showFileError(String title, String format, Exception ex) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.initOwner(stage);
        alert.setTitle(title);
        alert.setHeaderText("Could not " + title.toLowerCase(Locale.ROOT).replace(" failed", "") + " " + format);
        alert.setContentText(ex.getMessage());
        alert.getDialogPane().getStylesheets().setAll(stylesheets);
        alert.showAndWait();
    }

    private void cancelSearch() {
        searchId++;
        thinking = false;
        engine.stop();
        Searcher neural = neuralEngine;
        if (neural != null && neural != engine) neural.stop();
    }

    private boolean isGameOver() {
        if (checkClockFlag()) return true;
        return legalCount == 0
                || board.halfmoveClock() >= 100
                || board.isInsufficientMaterial()
                || board.repetitionCount() >= 2;
    }

    private int choosePromotion(List<Integer> candidates) {
        ChoiceDialog<String> dialog = new ChoiceDialog<>("Queen", "Queen", "Rook", "Bishop", "Knight");
        dialog.setTitle("Promotion");
        dialog.setHeaderText("Promote the pawn to:");
        dialog.getDialogPane().getStylesheets().setAll(stylesheets);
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
        final Searcher searcher = selectedEngine();

        // The search gets its own board (the game replayed from the start), so the UI board is never touched.
        Board searchBoard = Board.fromFen(gameStartFen);
        for (int m : moveHistory) searchBoard.makeMove(m);
        final Side mover = searchBoard.sideToMove();
        final boolean timedGame = clockEnabled;

        if (engineMove) status.setText("The engine ponders...");
        executor.submit(() -> {
            SearchResult result;
            if (engineMove && timedGame) {
                long searchStartedAt = System.nanoTime();
                long remaining = clock.remaining(mover);
                long safeRemaining = Math.max(1, remaining - CLOCK_SAFETY_MS);
                long allocation = Math.max(1, remaining / 20 + clock.increment() / 2);
                long budget = Math.min(MAX_ENGINE_MOVE_MS, Math.min(safeRemaining, allocation));
                long hardDeadline = searchStartedAt + safeRemaining * 1_000_000L;
                result = searcher.searchTimed(searchBoard, 30, budget, hardDeadline);
            } else {
                long budget = engineMove ? UNLIMITED_ENGINE_MOVE_MS : ANALYSIS_MS;
                result = searcher.searchTimed(searchBoard, 30, budget);
            }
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

    /** When the game is over, the gauge shows the result instead of an evaluation. */
    private void showGameEndEval() {
        if (clockEnded) {
            if (clockDraw) {
                setEval(0, 0.5, "1/2-1/2");
            } else {
                boolean whiteWon = flaggedSide == Side.BLACK;
                setEval(0, whiteWon ? 1.0 : 0.0, whiteWon ? "1-0" : "0-1");
            }
            engineInfo.setText("");
            return;
        }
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
        boardView.setEvalFraction(whiteFraction);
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

    // ---------- refreshing the screen ----------

    private void refresh() {
        legalCount = MoveGenerator.generateLegal(board, legalMoves);
        updateBoardView();
        updateStatus();
        updateMoveList();
        updateFallen();
        if (isGameOver()) {
            clock.pause();
            showGameEndEval();
        } else {
            if (clockEnabled) clock.resume();
            maybeStartSearch();
        }
    }

    private void updateBoardView() {
        int lastFrom = Square.NONE;
        int lastTo = Square.NONE;
        if (!moveHistory.isEmpty()) {
            int last = moveHistory.get(moveHistory.size() - 1);
            lastFrom = Move.from(last);
            lastTo = Move.to(last);
        }
        Side stm = board.sideToMove();
        int checkSquare = board.isInCheck(stm) ? board.kingSquare(stm) : Square.NONE;
        boardView.setView(board, flipped(), selected, legalMoves, legalCount, lastFrom, lastTo, checkSquare);
    }

    private void updateStatus() {
        if (clockEnded) {
            if (clockDraw) status.setText("Draw on time: the opponent cannot mate.");
            else status.setText((flaggedSide == Side.WHITE ? "Black" : "White") + " wins on time.");
            return;
        }
        Side stm = board.sideToMove();
        if (legalCount == 0) {
            if (board.isInCheck(stm)) {
                status.setText("Checkmate! " + (stm == Side.WHITE ? "Black" : "White") + " wins the realm.");
            } else {
                status.setText("Stalemate. The battle is a draw.");
            }
        } else if (board.isInsufficientMaterial()) {
            status.setText("Draw: too few pieces remain.");
        } else if (board.repetitionCount() >= 2) {
            status.setText("Draw by threefold repetition.");
        } else if (board.halfmoveClock() >= 100) {
            status.setText("Draw by the fifty-move rule.");
        } else {
            status.setText((stm == Side.WHITE ? "White" : "Black") + " to move"
                    + (board.isInCheck(stm) ? " (check!)" : ""));
        }
    }

    private void updateMoveList() {
        moveRows.clear();
        StringBuilder row = new StringBuilder();
        Board position = Board.fromFen(gameStartFen);
        for (int i = 0; i < moveHistory.size(); i++) {
            String uci = Move.toUci(moveHistory.get(i));
            if (position.sideToMove() == Side.WHITE) {
                if (row.length() > 0) moveRows.add(row.toString());
                row = new StringBuilder(position.fullmoveNumber() + ". " + uci);
            } else {
                if (row.length() == 0) {
                    row = new StringBuilder(position.fullmoveNumber() + "... " + uci);
                } else {
                    row.append("   ").append(uci);
                }
            }
            position.makeMove(moveHistory.get(i));
        }
        if (row.length() > 0) moveRows.add(row.toString());
        if (!moveRows.isEmpty()) moveList.scrollTo(moveRows.size() - 1);
    }

    private void updateFallen() {
        fallenWhite.show(true, missing(Side.WHITE));
        fallenBlack.show(false, missing(Side.BLACK));
        int diff = balance();
        material.setText(diff == 0
                ? "Material: even"
                : "Material: " + (diff > 0 ? "White" : "Black") + " +" + Math.abs(diff));
    }

    private int[] missing(Side side) {
        PieceType[] types = PieceType.values();
        int[] result = new int[5];
        for (int t = 0; t < 5; t++) {
            result[t] = Math.max(0, START_COUNTS[t] - Long.bitCount(board.pieces(side, types[t])));
        }
        return result;
    }

    private int balance() {
        PieceType[] types = PieceType.values();
        int sum = 0;
        for (int t = 0; t < 5; t++) {
            sum += PIECE_VALUES[t] * (Long.bitCount(board.pieces(Side.WHITE, types[t]))
                    - Long.bitCount(board.pieces(Side.BLACK, types[t])));
        }
        return sum;
    }

    public static void main(String[] args) {
        launch(args);
    }
}