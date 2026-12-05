package com.neurochess.core;

public final class MoveGenerator {
    private MoveGenerator() {}

    public static final int MAX_MOVES = 256;

    /** Fills `moves` with pseudo-legal moves for the side to move and returns how many. */
    public static int generate(Board board, int[] moves) {
        Side us = board.sideToMove();
        long own = board.occupancy(us);
        long enemy = board.occupancy(us.opposite());
        long occ = own | enemy;

        int n = 0;
        n = pawnMoves(board, us, enemy, occ, moves, n);
        n = pieceMoves(board, us, PieceType.KNIGHT, own, enemy, occ, moves, n);
        n = pieceMoves(board, us, PieceType.BISHOP, own, enemy, occ, moves, n);
        n = pieceMoves(board, us, PieceType.ROOK, own, enemy, occ, moves, n);
        n = pieceMoves(board, us, PieceType.QUEEN, own, enemy, occ, moves, n);
        n = pieceMoves(board, us, PieceType.KING, own, enemy, occ, moves, n);
        n = castlingMoves(board, us, occ, moves, n);
        return n;
    }

    /** Fills `moves` with fully legal moves and returns how many. Leaves the board unchanged. */
    public static int generateLegal(Board board, int[] moves) {
        int[] pseudo = new int[MAX_MOVES];
        int count = generate(board, pseudo);
        Side us = board.sideToMove();
        int n = 0;
        for (int i = 0; i < count; i++) {
            board.makeMove(pseudo[i]);
            if (!board.isInCheck(us)) moves[n++] = pseudo[i];
            board.unmakeMove(pseudo[i]);
        }
        return n;
    }

    private static int addTargets(int from, long targets, long enemy, int[] moves, int n) {
        while (targets != 0) {
            int to = Long.numberOfTrailingZeros(targets);
            targets &= targets - 1;
            boolean capture = ((enemy >>> to) & 1L) != 0;
            moves[n++] = Move.of(from, to, capture ? Move.CAPTURE : Move.QUIET);
        }
        return n;
    }

    private static int pieceMoves(Board board, Side us, PieceType type,
                                  long own, long enemy, long occ, int[] moves, int n) {
        long bb = board.pieces(us, type);
        while (bb != 0) {
            int from = Long.numberOfTrailingZeros(bb);
            bb &= bb - 1;
            long attacks = switch (type) {
                case KNIGHT -> Attacks.knight(from);
                case BISHOP -> Attacks.bishop(from, occ);
                case ROOK -> Attacks.rook(from, occ);
                case QUEEN -> Attacks.queen(from, occ);
                case KING -> Attacks.king(from);
                default -> throw new IllegalArgumentException("Not a piece handled here: " + type);
            };
            n = addTargets(from, attacks & ~own, enemy, moves, n);
        }
        return n;
    }

    private static int addPromotions(int from, int to, boolean capture, int[] moves, int n) {
        int base = capture ? Move.PROMO_KNIGHT_CAPTURE : Move.PROMO_KNIGHT;
        for (int i = 0; i < 4; i++) {           // knight, bishop, rook, queen
            moves[n++] = Move.of(from, to, base + i);
        }
        return n;
    }

    private static int pawnMoves(Board board, Side us, long enemy, long occ, int[] moves, int n) {
        boolean white = us == Side.WHITE;
        int dir = white ? 8 : -8;
        int startRank = white ? 1 : 6;
        int beforePromoRank = white ? 6 : 1;
        int ep = board.enPassantSquare();

        long pawns = board.pieces(us, PieceType.PAWN);
        while (pawns != 0) {
            int from = Long.numberOfTrailingZeros(pawns);
            pawns &= pawns - 1;
            int rank = Square.rank(from);
            boolean promoting = rank == beforePromoRank;

            int one = from + dir;
            if (((occ >>> one) & 1L) == 0) {
                if (promoting) {
                    n = addPromotions(from, one, false, moves, n);
                } else {
                    moves[n++] = Move.of(from, one, Move.QUIET);
                    int two = one + dir;
                    if (rank == startRank && ((occ >>> two) & 1L) == 0) {
                        moves[n++] = Move.of(from, two, Move.DOUBLE_PUSH);
                    }
                }
            }

            long attacks = Attacks.pawn(us, from);
            long captures = attacks & enemy;
            while (captures != 0) {
                int to = Long.numberOfTrailingZeros(captures);
                captures &= captures - 1;
                if (promoting) {
                    n = addPromotions(from, to, true, moves, n);
                } else {
                    moves[n++] = Move.of(from, to, Move.CAPTURE);
                }
            }

            if (ep != Square.NONE && ((attacks >>> ep) & 1L) != 0) {
                moves[n++] = Move.of(from, ep, Move.EN_PASSANT);
            }
        }
        return n;
    }

    private static int castlingMoves(Board board, Side us, long occ, int[] moves, int n) {
        int rights = board.castlingRights();
        boolean white = us == Side.WHITE;
        int ksRight = white ? Board.WHITE_KINGSIDE : Board.BLACK_KINGSIDE;
        int qsRight = white ? Board.WHITE_QUEENSIDE : Board.BLACK_QUEENSIDE;
        if ((rights & (ksRight | qsRight)) == 0) return n;

        int base = white ? 0 : 56;              // a1 = 0, a8 = 56
        int kingFrom = base + 4;                // e1 / e8
        Side them = us.opposite();
        if (((board.pieces(us, PieceType.KING) >>> kingFrom) & 1L) == 0) return n;
        if (board.isSquareAttacked(kingFrom, them)) return n;   // cannot castle out of check

        long rooks = board.pieces(us, PieceType.ROOK);

        if ((rights & ksRight) != 0
                && ((rooks >>> (base + 7)) & 1L) != 0
                && ((occ >>> (base + 5)) & 1L) == 0
                && ((occ >>> (base + 6)) & 1L) == 0
                && !board.isSquareAttacked(base + 5, them)
                && !board.isSquareAttacked(base + 6, them)) {
            moves[n++] = Move.of(kingFrom, base + 6, Move.KING_CASTLE);
        }

        if ((rights & qsRight) != 0
                && ((rooks >>> base) & 1L) != 0
                && ((occ >>> (base + 1)) & 1L) == 0
                && ((occ >>> (base + 2)) & 1L) == 0
                && ((occ >>> (base + 3)) & 1L) == 0
                && !board.isSquareAttacked(base + 3, them)
                && !board.isSquareAttacked(base + 2, them)) {
            moves[n++] = Move.of(kingFrom, base + 2, Move.QUEEN_CASTLE);
        }
        return n;
    }
}