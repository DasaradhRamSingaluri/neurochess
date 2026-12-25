package com.neurochess.engine;

import com.neurochess.core.Board;
import com.neurochess.core.Side;

/** Plays two search configurations against each other and reports the score and an Elo estimate. */
public final class Match {
    private static final String[] OPENINGS = {
            "rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2",
            "rnbqkbnr/pp1ppppp/8/2p5/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2",
            "rnbqkbnr/ppp1pppp/8/3p4/3P4/8/PPP1PPPP/RNBQKBNR w KQkq - 0 2",
            "rnbqkb1r/pppppppp/5n2/8/3P4/8/PPP1PPPP/RNBQKBNR w KQkq - 1 2",
            "rnbqkbnr/pppp1ppp/8/4p3/2P5/8/PP1PPPPP/RNBQKBNR w KQkq - 0 2",
            "r1bqkbnr/pppp1ppp/2n5/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3",
            "rnbqkbnr/pppp1ppp/4p3/8/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2",
            "rnbqkbnr/pp2pppp/2p5/3p4/3PP3/8/PPP2PPP/RNBQKBNR w KQkq - 0 3",
            "r1bqkbnr/pppp1ppp/2n5/1B2p3/4P3/5N2/PPPP1PPP/RNBQK2R b KQkq - 3 3",
            "rnbqkbnr/ppp1pppp/8/3p4/2PP4/8/PP2PPPP/RNBQKBNR b KQkq c3 0 2",
            "rnbqkbnr/ppp1pppp/8/3p4/8/5N2/PPPPPPPP/RNBQKB1R w KQkq - 0 2",
            "rnbqkb1r/pppp1ppp/5n2/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3"
    };

    private static final int MAX_PLIES = 300;
    private static final int ADJUDICATE_CP = 700;       // a lead this big...
    private static final int ADJUDICATE_SEARCHES = 6;   // ...for this many searches in a row ends the game

    private Match() {}

    public record Result(int winsA, int draws, int winsB) {
        public int games() {
            return winsA + draws + winsB;
        }

        public double score() {
            return (winsA + 0.5 * draws) / games();
        }

        /** Elo difference of A over B implied by the score (very noisy for small matches). */
        public double eloDifference() {
            double s = Math.min(0.99, Math.max(0.01, score()));
            return -400.0 * Math.log10(1.0 / s - 1.0);
        }
    }

    public static Result play(SearchConfig a, SearchConfig b, int rounds, long millisPerMove) {
        return play(a, new HandcraftedEvaluator(), b, new HandcraftedEvaluator(), rounds, millisPerMove);
    }

    public static Result play(SearchConfig a, Evaluator evalA,
                              SearchConfig b, Evaluator evalB,
                              int rounds, long millisPerMove) {
        Searcher engineA = new Searcher(a, evalA);
        Searcher engineB = new Searcher(b, evalB);
        int winsA = 0;
        int draws = 0;
        int winsB = 0;
        int total = rounds * OPENINGS.length * 2;
        int game = 0;

        for (int round = 0; round < rounds; round++) {
            for (String fen : OPENINGS) {
                for (int colour = 0; colour < 2; colour++) {
                    boolean aIsWhite = colour == 0;
                    engineA.newGame();
                    engineB.newGame();
                    double whiteScore = playGame(fen, aIsWhite ? engineA : engineB,
                            aIsWhite ? engineB : engineA, millisPerMove);
                    double aScore = aIsWhite ? whiteScore : 1.0 - whiteScore;
                    String outcome;
                    if (aScore > 0.75) {
                        winsA++;
                        outcome = "A wins";
                    } else if (aScore < 0.25) {
                        winsB++;
                        outcome = "B wins";
                    } else {
                        draws++;
                        outcome = "draw";
                    }
                    game++;
                    System.out.printf("game %d/%d (A plays %s): %s   [A %d - draws %d - B %d]%n",
                            game, total, aIsWhite ? "white" : "black", outcome, winsA, draws, winsB);
                }
            }
        }
        return new Result(winsA, draws, winsB);
    }

    /** Returns White's score: 1 for a White win, 0.5 for a draw, 0 for a Black win. */
    private static double playGame(String fen, Searcher white, Searcher black, long millisPerMove) {
        Board board = Board.fromFen(fen);
        int streak = 0;                                  // > 0: White is clearly ahead, < 0: Black
        for (int ply = 0; ply < MAX_PLIES; ply++) {
            if (board.isInsufficientMaterial() || board.repetitionCount() >= 2
                    || board.halfmoveClock() >= 100) {
                return 0.5;
            }
            Side mover = board.sideToMove();
            Searcher engine = mover == Side.WHITE ? white : black;
            SearchResult r = engine.searchTimed(board, 30, millisPerMove);

            if (r.bestMove() == Searcher.NO_MOVE) {
                if (board.isInCheck(mover)) return mover == Side.WHITE ? 0.0 : 1.0;   // checkmate
                return 0.5;                                                          // stalemate
            }

            int whiteScore = mover == Side.WHITE ? r.score() : -r.score();
            if (whiteScore >= ADJUDICATE_CP) {
                streak = streak > 0 ? streak + 1 : 1;
            } else if (whiteScore <= -ADJUDICATE_CP) {
                streak = streak < 0 ? streak - 1 : -1;
            } else {
                streak = 0;
            }
            if (streak >= ADJUDICATE_SEARCHES) return 1.0;
            if (streak <= -ADJUDICATE_SEARCHES) return 0.0;

            board.makeMove(r.bestMove());
        }
        return 0.5;
    }

    /** Run from IntelliJ: A = strong configuration, B = exact configuration. Optional args: rounds, ms per move. */
    public static void main(String[] args) {
        int rounds = args.length > 0 ? Integer.parseInt(args[0]) : 1;
        long millis = args.length > 1 ? Long.parseLong(args[1]) : 100;

        SearchConfig a = SearchConfig.strong(20);
        SearchConfig b = SearchConfig.exact(20);
        System.out.printf("A = strong, B = exact, %d ms per move, %d games%n",
                millis, rounds * OPENINGS.length * 2);
        Result result = play(a, b, rounds, millis);

        System.out.printf("%nA: %d wins, %d draws, %d losses (score %.1f%%)%n",
                result.winsA(), result.draws(), result.winsB(), 100.0 * result.score());
        System.out.printf("Estimated Elo difference (A over B): %+.0f%n", result.eloDifference());
        System.out.println("Note: with only a few dozen games the error bar is roughly +/- 100 Elo.");
    }
}