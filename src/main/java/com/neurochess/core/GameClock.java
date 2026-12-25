package com.neurochess.core;

import java.util.Objects;
import java.util.function.LongSupplier;

/** A monotonic, UI-independent Fischer/Bronstein game clock. */
public final class GameClock {
    private static final long NANOS_PER_MILLI = 1_000_000L;

    private final LongSupplier nanoTime;
    private long whiteMs;
    private long blackMs;
    private long incrementMs;
    private long delayMs;
    private long turnElapsedNanos;
    private long segmentStartNanos;
    private Side sideToMove;
    private boolean enabled;
    private boolean running;

    /** Creates a disabled clock, suitable for an unlimited game. */
    public GameClock() {
        this(0, 0, 0);
    }

    public GameClock(long initialMs, long incrementMs, long delayMs) {
        this(initialMs, incrementMs, delayMs, System::nanoTime);
    }

    GameClock(long initialMs, long incrementMs, long delayMs, LongSupplier nanoTime) {
        this.nanoTime = Objects.requireNonNull(nanoTime, "nanoTime");
        reset(initialMs, incrementMs, delayMs);
    }

    /** Resets both players' clocks. An initial time of zero disables clock enforcement. */
    public synchronized void reset(long initialMs, long incrementMs, long delayMs) {
        if (initialMs < 0 || incrementMs < 0 || delayMs < 0) {
            throw new IllegalArgumentException("clock times must not be negative");
        }
        whiteMs = initialMs;
        blackMs = initialMs;
        this.incrementMs = incrementMs;
        this.delayMs = delayMs;
        enabled = initialMs > 0;
        sideToMove = null;
        turnElapsedNanos = 0;
        segmentStartNanos = 0;
        running = false;
    }

    /** Starts the selected side immediately, without resetting either remaining time. */
    public synchronized void start(Side firstSide) {
        sideToMove = Objects.requireNonNull(firstSide, "firstSide");
        turnElapsedNanos = 0;
        segmentStartNanos = nanoTime.getAsLong();
        running = enabled && !isFlagged(firstSide);
    }

    /** Completes the current move, applies its increment, and selects the opponent. */
    public synchronized void switchTurn() {
        if (sideToMove == null) {
            throw new IllegalStateException("clock has not been started");
        }
        long now = nanoTime.getAsLong();
        boolean wasRunning = running;
        long moverRemaining = remainingAt(sideToMove, elapsedAt(now));
        if (enabled) {
            setRemaining(sideToMove, moverRemaining);
            if (moverRemaining == 0) {
                running = false;
                turnElapsedNanos = 0;
                return;
            }
            setRemaining(sideToMove, saturatedAdd(moverRemaining, incrementMs));
        }

        sideToMove = sideToMove.opposite();
        turnElapsedNanos = 0;
        segmentStartNanos = now;
        running = enabled && wasRunning;
    }

    public synchronized void pause() {
        if (!running) return;
        long now = nanoTime.getAsLong();
        turnElapsedNanos = saturatedAdd(turnElapsedNanos, elapsedSince(segmentStartNanos, now));
        running = false;
    }

    public synchronized void resume() {
        if (!enabled || sideToMove == null || isFlagged(sideToMove) || running) return;
        segmentStartNanos = nanoTime.getAsLong();
        running = true;
    }

    /** Returns the current remaining time, including elapsed time on the active clock. */
    public synchronized long remaining(Side side) {
        Objects.requireNonNull(side, "side");
        if (!enabled) return Long.MAX_VALUE;
        long elapsed = side == sideToMove ? elapsedAt(nanoTime.getAsLong()) : 0;
        return remainingAt(side, elapsed);
    }

    public synchronized long increment() {
        return incrementMs;
    }

    public synchronized boolean isFlagged(Side side) {
        return enabled && remaining(side) == 0;
    }

    /** A flag is a draw when the opponent has no mating material or the position is dead. */
    public synchronized boolean isDrawOnFlag(Board board) {
        Objects.requireNonNull(board, "board");
        return sideToMove != null && isFlagged(sideToMove)
                && (board.isInsufficientMaterial() || !board.hasMatingMaterial(sideToMove.opposite()));
    }

    public synchronized boolean isEnabled() {
        return enabled;
    }

    public synchronized boolean isRunning() {
        return running;
    }

    public synchronized Side sideToMove() {
        return sideToMove;
    }

    private long elapsedAt(long now) {
        return running ? saturatedAdd(turnElapsedNanos, elapsedSince(segmentStartNanos, now))
                : turnElapsedNanos;
    }

    private long remainingAt(Side side, long elapsedNanos) {
        long remaining = side == Side.WHITE ? whiteMs : blackMs;
        long chargedMs = Math.max(0, elapsedNanos / NANOS_PER_MILLI - delayMs);
        return Math.max(0, remaining - chargedMs);
    }

    private void setRemaining(Side side, long remaining) {
        if (side == Side.WHITE) whiteMs = remaining;
        else blackMs = remaining;
    }

    private static long elapsedSince(long start, long now) {
        return Math.max(0, now - start);
    }

    private static long saturatedAdd(long left, long right) {
        if (Long.MAX_VALUE - left < right) return Long.MAX_VALUE;
        return left + right;
    }
}