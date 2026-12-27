/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.emulation;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

/**
 * The host can always be slower than expected, so upper limits of time are generous.
 */
public class CpuClockTest {

    @Test(timeout = 10000)
    public void runIsNotFasterThanTargetFrequency() {
        CpuClock clock = new CpuClock(100);
        clock.start();
        // 20,000 cycles at 100 kHz take 200 ms
        long millis = measureMillis(() -> execute(clock, 20_000));
        assertTrue("Took " + millis + " ms", millis >= 195);
        assertTrue("Took " + millis + " ms", millis < 1000);
    }

    @Test(timeout = 10000)
    public void cpuIsNeverAheadOfRealTime() {
        CpuClock clock = new CpuClock(100);
        int batches = 400;
        long[] late = new long[batches];
        long start = System.nanoTime();
        clock.start();
        for (int i = 0; i < batches; i++) {
            clock.addCycles(25); // 250 us
            late[i] = System.nanoTime() - start - (i + 1) * 250_000L;
            assertTrue("Batch " + i + " ended " + -late[i] + " ns early", late[i] >= 0);
        }
        Arrays.sort(late);
        long median = late[batches / 2];
        assertTrue("Batches usually end " + median + " ns late", median < 250_000);
    }

    @Test(timeout = 10000)
    public void batchTakesAsLongAsSingleCycles() {
        CpuClock clock = new CpuClock(100);
        clock.start();
        long millis = measureMillis(() -> clock.addCycles(20_000));
        assertTrue("Took " + millis + " ms", millis >= 195);
    }

    @Test(timeout = 10000)
    public void lateCpuCatchesUp() throws InterruptedException {
        CpuClock clock = new CpuClock(100);
        clock.start();
        long start = System.nanoTime();
        execute(clock, 5_000);
        Thread.sleep(60);
        execute(clock, 15_000);
        long millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        assertTrue("Took " + millis + " ms", millis >= 195);
        assertTrue("Took " + millis + " ms", millis < 250);
    }

    @Test(timeout = 10000)
    public void longDelayIsNotCaughtUp() throws InterruptedException {
        CpuClock clock = new CpuClock(100);
        clock.start();
        clock.addCycles(100);
        Thread.sleep(300);
        clock.addCycles(100);
        long millis = measureMillis(() -> execute(clock, 10_000));
        assertTrue("Took " + millis + " ms", millis >= 95);
    }

    @Test(timeout = 10000)
    public void unlimitedClockDoesNotWait() {
        CpuClock clock = CpuClock.unlimited();
        clock.start();
        clock.addCycles(Long.MAX_VALUE / 2);
        assertTrue(Double.isInfinite(clock.getTargetFrequencyKHz()));
    }

    @Test(timeout = 10000)
    public void nothingIsThrottledOutsideOfRun() {
        CpuClock clock = new CpuClock(0.001);
        clock.addCycles(1_000_000);
        clock.start();
        clock.stop();
        clock.addCycles(1_000_000);
    }

    @Test(timeout = 10000)
    public void frequencyChangeEndsCurrentWait() throws InterruptedException {
        CpuClock clock = new CpuClock(0.001); // one cycle takes a second
        clock.start();
        Thread execution = new Thread(() -> clock.addCycles(3600));
        execution.start();
        Thread.sleep(50);
        assertTrue(execution.isAlive());
        clock.setTargetFrequencyKHz(1000);
        execution.join();
        assertEquals(1000, clock.getTargetFrequencyKHz(), 0);
    }

    @Test(timeout = 10000)
    public void frequencyCanBeLoweredDuringRun() {
        CpuClock clock = CpuClock.unlimited();
        clock.start();
        execute(clock, 1000);
        clock.setTargetFrequencyKHz(100);
        long millis = measureMillis(() -> execute(clock, 10_001));
        assertTrue("Took " + millis + " ms", millis >= 95);
    }

    @Test(timeout = 10000)
    public void stopEndsCurrentWait() throws InterruptedException {
        CpuClock clock = new CpuClock(0.001);
        clock.start();
        Thread execution = new Thread(() -> clock.addCycles(3600));
        execution.start();
        Thread.sleep(50);
        assertTrue(execution.isAlive());
        clock.stop();
        execution.join();
    }

    @Test(timeout = 10000)
    public void interruptEndsCurrentWaitAndIsKept() throws InterruptedException {
        CpuClock clock = new CpuClock(0.001);
        clock.start();
        boolean[] interrupted = new boolean[1];
        Thread execution = new Thread(() -> {
            clock.addCycles(3600);
            interrupted[0] = Thread.currentThread().isInterrupted();
        });
        execution.start();
        execution.interrupt();
        execution.join();
        assertTrue(interrupted[0]);
    }

    @Test(timeout = 20000)
    public void measuredFrequencyIsCloseToTarget() {
        CpuClock clock = new CpuClock(2000);
        assertTrue(Double.isNaN(clock.getMeasuredFrequencyKHz()));
        clock.start();
        assertTrue(Double.isNaN(clock.getMeasuredFrequencyKHz()));
        execute(clock, 1_200_000);
        assertEquals(2000, clock.getMeasuredFrequencyKHz(), 200);

        clock.setTargetFrequencyKHz(500);
        execute(clock, 400_000);
        assertEquals(500, clock.getMeasuredFrequencyKHz(), 50);

        clock.stop();
        assertTrue(Double.isNaN(clock.getMeasuredFrequencyKHz()));
    }

    @Test
    public void listenersGetAllCycles() {
        CpuClock clock = new CpuClock(1000);
        List<Long> first = new ArrayList<>();
        List<Long> second = new ArrayList<>();
        PassedCyclesListener firstListener = first::add;
        PassedCyclesListener secondListener = second::add;
        clock.addPassedCyclesListener(firstListener);
        clock.addCycles(4);
        clock.addPassedCyclesListener(secondListener);
        clock.start();
        clock.addCycles(7);
        clock.removePassedCyclesListener(firstListener);
        clock.removePassedCyclesListener(firstListener);
        clock.addCycles(11);
        clock.removePassedCyclesListener(secondListener);
        clock.addCycles(13);
        assertEquals(List.of(4L, 7L), first);
        assertEquals(List.of(7L, 11L), second);
    }

    @Test
    public void frequencyMustBePositive() {
        CpuClock clock = new CpuClock(1);
        for (double invalid : new double[]{0, -1, Double.NaN, Double.NEGATIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> new CpuClock(invalid));
            assertThrows(IllegalArgumentException.class, () -> clock.setTargetFrequencyKHz(invalid));
        }
        assertEquals(1, clock.getTargetFrequencyKHz(), 0);
    }

    private static void execute(CpuClock clock, int cycles) {
        for (int i = 0; i < cycles; i += 4) {
            clock.addCycles(4);
        }
    }

    private static long measureMillis(Runnable action) {
        long start = System.nanoTime();
        action.run();
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    }
}
