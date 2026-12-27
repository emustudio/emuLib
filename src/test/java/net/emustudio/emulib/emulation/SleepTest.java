/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.emulation;

import org.junit.Test;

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

    @Test(timeout = 5000)
    public void interruptEndsSleep() {
        Thread.currentThread().interrupt();
        Sleep.precise(TimeUnit.HOURS.toNanos(1));
        assertTrue(Thread.interrupted());
    }
}
