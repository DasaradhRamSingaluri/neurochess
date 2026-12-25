package com.neurochess.core;

import java.util.List;

/** Exports a game's main line as PGN with standard algebraic move notation. */
public final class PgnExporter {
    private PgnExporter() {}

    public static String export(String startingFen, List<Integer> moves, String result) {
        if (!isResult(result)) throw new IllegalArgumentException("Bad PGN result: " + result);
        Board board = Board.fromFen(startingFen);
        StringBuilder pgn = new StringBuilder("[Event \"NeuroChess Game\"]\n")
                .append("[Result \"").append(result).append("\"]\n");
        if (!Board.START_FEN.equals(startingFen)) {
            pgn.append("[SetUp \"1\"]\n[FEN \"").append(escapeTag(startingFen)).append("\"]\n");
        }
        pgn.append('\n');

        StringBuilder movetext = new StringBuilder();
        for (int i = 0; i < moves.size(); i++) {
            int move = moves.get(i);
            int[] legal = new int[MoveGenerator.MAX_MOVES];
            int count = MoveGenerator.generateLegal(board, legal);
            if (!contains(legal, count, move)) {
                throw new IllegalArgumentException("Illegal move at ply " + (i + 1) + ": " + Move.toUci(move));
            }

            String san = toSan(board, move, legal, count);
            Side mover = board.sideToMove();
            int moveNumber = board.fullmoveNumber();
            board.makeMove(move);
            if (board.isInCheck(board.sideToMove())) {
                int[] replies = new int[MoveGenerator.MAX_MOVES];
                san += MoveGenerator.generateLegal(board, replies) == 0 ? "#" : "+";
            }

            if (mover == Side.WHITE) {
                if (movetext.length() > 0) movetext.append(' ');
                movetext.append(moveNumber).append(". ").append(san);
            } else if (movetext.length() == 0) {
                movetext.append(moveNumber).append("... ").append(san);
            } else {
                movetext.append(' ').append(san);
            }
        }
        if (movetext.length() > 0) pgn.append(movetext).append(' ');
        return pgn.append(result).append('\n').toString();
    }

    private static boolean isResult(String result) {
        return "1-0".equals(result) || "0-1".equals(result)
                || "1/2-1/2".equals(result) || "*".equals(result);
    }

    private static String escapeTag(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static boolean contains(int[] moves, int count, int target) {
        for (int i = 0; i < count; i++) {
            if (moves[i] == target) return true;
        }
        return false;
    }

    private static String toSan(Board board, int move, int[] legal, int count) {
        if (Move.flags(move) == Move.KING_CASTLE) return "O-O";
        if (Move.flags(move) == Move.QUEEN_CASTLE) return "O-O-O";

        int from = Move.from(move);
        int to = Move.to(move);
        char piece = Character.toUpperCase(board.pieceCharAt(from));
        StringBuilder san = new StringBuilder();
        if (piece != 'P') {
            san.append(piece);
            boolean sameFile = false;
            boolean sameRank = false;
            for (int i = 0; i < count; i++) {
                int other = legal[i];
                if (other == move || Move.to(other) != to
                        || Character.toUpperCase(board.pieceCharAt(Move.from(other))) != piece) continue;
                sameFile |= Square.file(Move.from(other)) == Square.file(from);
                sameRank |= Square.rank(Move.from(other)) == Square.rank(from);
            }
            if (sameFile && sameRank) {
                san.append((char) ('a' + Square.file(from))).append((char) ('1' + Square.rank(from)));
            } else if (sameFile) {
                san.append((char) ('1' + Square.rank(from)));
            } else if (sameRank) {
                san.append((char) ('a' + Square.file(from)));
            }
        } else if (Move.isCapture(move)) {
            san.append((char) ('a' + Square.file(from)));
        }
        if (Move.isCapture(move)) san.append('x');
        san.append(Square.name(to));
        if (Move.isPromotion(move)) {
            san.append('=').append(promotionLetter(Move.promotionType(move)));
        }
        return san.toString();
    }

    private static char promotionLetter(PieceType type) {
        return switch (type) {
            case KNIGHT -> 'N';
            case BISHOP -> 'B';
            case ROOK -> 'R';
            case QUEEN -> 'Q';
            default -> throw new IllegalArgumentException("Invalid promotion type: " + type);
        };
    }
}