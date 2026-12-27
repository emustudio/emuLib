/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.emulation;

import org.junit.Test;

import java.util.Arrays;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

public class SleepTest {

    @Test(timeout = 5000)
    public void neverReturnsEarly() {
        for (long nanos : new long[]{0, -5, 1000, 500_000, 1_500_000, 3_000_000, 20_000_000}) {
            long start = System.nanoTime();
            Sleep.precise(nanos);
            long slept = System.nanoTime() - start;
            assertTrue(nanos + " ns, slept " + slept, slept >= nanos);
        }
    }

    @Test(timeout = 10000)
    public void usuallyEndsWithinSleepPrecision() {
        // Any single sleep can be late, because the host can run something else
        for (long nanos : new long[]{500_000, 1_500_000, 5_000_000}) {
            long[] late = new long[51];
            for (int i = 0; i < late.length; i++) {
                long start = System.nanoTime();
                Sleep.precise(nanos);
                late[i] = System.nanoTime() - start - nanos;
            }
            Arrays.sort(late);
            long median = late[late.length / 2];
            assertTrue(nanos + " ns, late by " + median, median <= Sleep.SLEEP_PRECISION);
        }
    }

    @Test
    public void sleepPrecisionIsMeasured() {
        assertTrue("Measured " + Sleep.SLEEP_PRECISION, Sleep.SLEEP_PRECISION >= 500_000);
    }

    @Test(timeout = 5000)
    public void interruptEndsSleep() {
        Thread.currentThread().interrupt();
        Sleep.precise(TimeUnit.HOURS.toNanos(1));
        assertTrue(Thread.interrupted());
    }
}
