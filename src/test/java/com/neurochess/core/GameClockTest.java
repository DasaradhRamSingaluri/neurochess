package com.neurochess.core;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class GameClockTest {
    @Test
    void startRunsTheSelectedSideImmediately() {
        AtomicLong now = new AtomicLong();
        GameClock clock = new GameClock(300_000, 3_000, 0, now::get);
        clock.start(Side.WHITE);

        now.addAndGet(1_250_000_000L);

        assertEquals(298_750, clock.remaining(Side.WHITE));
        assertEquals(300_000, clock.remaining(Side.BLACK));
        assertEquals(Side.WHITE, clock.sideToMove());
        assertTrue(clock.isRunning());
    }

    @Test
    void switchTurnAddsIncrementAndStartsOpponentClock() {
        AtomicLong now = new AtomicLong();
        GameClock clock = new GameClock(10_000, 2_000, 0, now::get);
        clock.start(Side.WHITE);
        now.addAndGet(500_000_000L);

        clock.switchTurn();

        assertEquals(11_500, clock.remaining(Side.WHITE));
        assertEquals(Side.BLACK, clock.sideToMove());
        assertEquals(10_000, clock.remaining(Side.BLACK));
        assertTrue(clock.isRunning());
    }

    @Test
    void delayIsSubtractedFromElapsedTimeOnlyOnceAcrossPause() {
        AtomicLong now = new AtomicLong();
        GameClock clock = new GameClock(10_000, 0, 500, now::get);
        clock.start(Side.WHITE);
        now.addAndGet(1_500_000_000L);
        assertEquals(9_000, clock.remaining(Side.WHITE));

        clock.pause();
        now.addAndGet(1_000_000_000L);
        assertEquals(9_000, clock.remaining(Side.WHITE));
        clock.resume();
        now.addAndGet(200_000_000L);

        assertEquals(8_800, clock.remaining(Side.WHITE));
    }

    @Test
    void flagAtZeroPreventsIncrementAndTurnSwitch() {
        AtomicLong now = new AtomicLong();
        GameClock clock = new GameClock(100, 1_000, 0, now::get);
        clock.start(Side.WHITE);
        now.addAndGet(100_000_000L);

        assertTrue(clock.isFlagged(Side.WHITE));
        clock.switchTurn();

        assertEquals(0, clock.remaining(Side.WHITE));
        assertEquals(Side.WHITE, clock.sideToMove());
        assertFalse(clock.isRunning());
    }

    @Test
    void flagWithInsufficientMatingMaterialIsADraw() {
        AtomicLong now = new AtomicLong();
        GameClock clock = new GameClock(100, 0, 0, now::get);
        clock.start(Side.WHITE);
        now.addAndGet(100_000_000L);
        Board bareKings = Board.fromFen("7k/8/8/8/8/8/8/K7 w - - 0 1");
        Board onlyFlaggedSideHasMaterial = Board.fromFen("7k/8/8/8/8/8/8/K2Q4 w - - 0 1");

        assertTrue(clock.isDrawOnFlag(bareKings));
        assertFalse(onlyFlaggedSideHasMaterial.isInsufficientMaterial());
        assertTrue(clock.isDrawOnFlag(onlyFlaggedSideHasMaterial));
    }

    @Test
    void pauseAndResumeExcludePausedTime() {
        AtomicLong now = new AtomicLong();
        GameClock clock = new GameClock(10_000, 0, 0, now::get);
        clock.start(Side.WHITE);
        now.addAndGet(1_000_000_000L);
        clock.pause();
        now.addAndGet(5_000_000_000L);
        assertEquals(9_000, clock.remaining(Side.WHITE));

        clock.resume();
        now.addAndGet(2_000_000_000L);

        assertEquals(7_000, clock.remaining(Side.WHITE));
    }

    @Test
    void resetRestoresBothTimesAndCanDisableClock() {
        AtomicLong now = new AtomicLong();
        GameClock clock = new GameClock(10_000, 500, 0, now::get);
        clock.start(Side.WHITE);
        now.addAndGet(2_000_000_000L);
        clock.reset(20_000, 1_000, 0);
        clock.start(Side.BLACK);

        assertEquals(20_000, clock.remaining(Side.WHITE));
        assertEquals(20_000, clock.remaining(Side.BLACK));

        clock.reset(0, 0, 0);
        clock.start(Side.WHITE);

        assertFalse(clock.isEnabled());
        assertFalse(clock.isFlagged(Side.WHITE));
        assertEquals(Long.MAX_VALUE, clock.remaining(Side.WHITE));
    }
}