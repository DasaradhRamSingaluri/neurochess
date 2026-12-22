package com.neurochess.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses a PGN game's main line into legal moves. */
public final class PgnImporter {
    private static final int NO_MOVE = -1;
    private static final Pattern TAG = Pattern.compile("^\\[([A-Za-z][A-Za-z0-9_]*)\\s+\"((?:\\\\.|[^\"])*)\"\\]$");
    private static final Pattern MOVE_NUMBER = Pattern.compile("^\\d+\\.(?:\\.\\.)?");
    private static final Pattern UCI = Pattern.compile("^[a-h][1-8][a-h][1-8][qrbn]?$");
    private static final Pattern SAN = Pattern.compile(
            "^(?<piece>[KQRBN])?(?<disambiguation>[a-h]?[1-8]?)(?<capture>x)?"
                    + "(?<to>[a-h][1-8])(?:=?(?<promotion>[QRBN]))?$");

    private PgnImporter() {}

    public record Game(String startingFen, List<Integer> moves) {
        public Game {
            moves = List.copyOf(moves);
        }
    }

    public static Game parse(String pgn) {
        if (pgn == null) throw new IllegalArgumentException("PGN is null");

        var tags = new java.util.HashMap<String, String>();
        StringBuilder movetext = new StringBuilder();
        for (String line : pgn.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                Matcher tag = TAG.matcher(trimmed);
                if (!tag.matches()) throw new IllegalArgumentException("Bad PGN tag: " + trimmed);
                tags.put(tag.group(1), unescape(tag.group(2)));
            } else {
                movetext.append(line).append('\n');
            }
        }

        String startingFen = tags.getOrDefault("FEN", Board.START_FEN);
        Board board;
        try {
            board = Board.fromFen(startingFen);
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("Bad starting FEN: " + startingFen, ex);
        }

        List<Integer> moves = new ArrayList<>();
        for (String rawToken : tokens(movetext.toString())) {
            String token = MOVE_NUMBER.matcher(rawToken).replaceFirst("");
            if (token.isEmpty() || token.startsWith("$") || token.equalsIgnoreCase("e.p.")) continue;
            if (isResult(token)) break;

            int move = parseMove(board, token);
            if (move == NO_MOVE) {
                throw new IllegalArgumentException("Invalid PGN move at ply " + (moves.size() + 1)
                        + ": " + rawToken);
            }
            board.makeMove(move);
            moves.add(move);
        }
        return new Game(startingFen, moves);
    }

    private static String unescape(String value) {
        return value.replace("\\\"", "\"").replace("\\\\", "\\");
    }

    private static boolean isResult(String token) {
        return token.equals("1-0") || token.equals("0-1")
                || token.equals("1/2-1/2") || token.equals("*");
    }

    private static List<String> tokens(String movetext) {
        List<String> result = new ArrayList<>();
        StringBuilder token = new StringBuilder();
        for (int i = 0; i < movetext.length(); i++) {
            char c = movetext.charAt(i);
            if (Character.isWhitespace(c)) {
                addToken(token, result);
            } else if (c == '{' || c == ';' || c == '(') {
                addToken(token, result);
                if (c == '{') {
                    int end = movetext.indexOf('}', i + 1);
                    if (end < 0) throw new IllegalArgumentException("Unclosed PGN comment");
                    i = end;
                } else if (c == ';') {
                    int end = movetext.indexOf('\n', i + 1);
                    i = end < 0 ? movetext.length() : end;
                } else {
                    i = skipVariation(movetext, i);
                }
            } else {
                token.append(c);
            }
        }
        addToken(token, result);
        return result;
    }

    private static int skipVariation(String movetext, int start) {
        int depth = 1;
        for (int i = start + 1; i < movetext.length(); i++) {
            char c = movetext.charAt(i);
            if (c == '{') {
                int end = movetext.indexOf('}', i + 1);
                if (end < 0) throw new IllegalArgumentException("Unclosed PGN comment");
                i = end;
            } else if (c == ';') {
                int end = movetext.indexOf('\n', i + 1);
                i = end < 0 ? movetext.length() : end;
            } else if (c == '(') {
                depth++;
            } else if (c == ')' && --depth == 0) {
                return i;
            }
        }
        throw new IllegalArgumentException("Unclosed PGN variation");
    }

    private static void addToken(StringBuilder token, List<String> tokens) {
        if (token.length() > 0) {
            tokens.add(token.toString());
            token.setLength(0);
        }
    }

    private static int parseMove(Board board, String rawToken) {
        String token = rawToken.replaceAll("[!?+#]+$", "");
        if (token.isEmpty()) return NO_MOVE;

        String coordinate = token.toLowerCase(Locale.ROOT);
        if (UCI.matcher(coordinate).matches()) {
            int[] legal = legalMoves(board);
            for (int move : legal) {
                if (Move.toUci(move).equals(coordinate)) return move;
            }
            return NO_MOVE;
        }

        String castle = token.replace('0', 'O');
        boolean kingSideCastle = castle.equals("O-O");
        boolean queenSideCastle = castle.equals("O-O-O");
        if (kingSideCastle || queenSideCastle) {
            int[] legal = legalMoves(board);
            int flag = kingSideCastle ? Move.KING_CASTLE : Move.QUEEN_CASTLE;
            for (int move : legal) {
                if (Move.flags(move) == flag) return move;
            }
            return NO_MOVE;
        }

        Matcher san = SAN.matcher(token);
        if (!san.matches()) return NO_MOVE;
        int to = Square.parse(san.group("to"));
        String disambiguation = san.group("disambiguation");
        String promotion = san.group("promotion");
        char piece = san.group("piece") == null ? 'P' : san.group("piece").charAt(0);
        boolean capture = san.group("capture") != null;
        if (piece == 'P' && (capture != (disambiguation.length() == 1)
                || (capture && (disambiguation.charAt(0) < 'a' || disambiguation.charAt(0) > 'h')))) {
            return NO_MOVE;
        }

        int match = NO_MOVE;
        for (int move : legalMoves(board)) {
            if (Move.to(move) != to || Move.isCapture(move) != capture) continue;
            char movingPiece = Character.toUpperCase(board.pieceCharAt(Move.from(move)));
            if (movingPiece != piece) continue;
            if (!matchesDisambiguation(move, disambiguation)) continue;
            if (promotion == null) {
                if (Move.isPromotion(move)) continue;
            } else if (!Move.isPromotion(move)
                    || promotionTypeLetter(Move.promotionType(move)) != promotion.charAt(0)) {
                continue;
            }
            if (match != NO_MOVE) return NO_MOVE;
            match = move;
        }
        return match;
    }

    private static int[] legalMoves(Board board) {
        int[] buffer = new int[MoveGenerator.MAX_MOVES];
        int count = MoveGenerator.generateLegal(board, buffer);
        return java.util.Arrays.copyOf(buffer, count);
    }

    private static boolean matchesDisambiguation(int move, String disambiguation) {
        int from = Move.from(move);
        for (int i = 0; i < disambiguation.length(); i++) {
            char c = disambiguation.charAt(i);
            if (c >= 'a' && c <= 'h' && Square.file(from) != c - 'a') return false;
            if (c >= '1' && c <= '8' && Square.rank(from) != c - '1') return false;
        }
        return true;
    }

    private static char promotionTypeLetter(PieceType type) {
        return switch (type) {
            case KNIGHT -> 'N';
            case BISHOP -> 'B';
            case ROOK -> 'R';
            case QUEEN -> 'Q';
            default -> throw new IllegalArgumentException("Invalid promotion type: " + type);
        };
    }
}