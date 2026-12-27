/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.emulation;

import java.util.concurrent.TimeUnit;

/**
 * Sleeping with a precision better than one millisecond.
 */
public final class Sleep {
    // Thread.sleep() can take this much longer than requested
    private static final long SLEEP_TOLERANCE = TimeUnit.MILLISECONDS.toNanos(2);

    private Sleep() {
    }

    /**
     * Sleeps for the given time. It never returns early, unless the thread is interrupted; then it returns at once and
     * the thread stays interrupted.
     * <p>
     * The last two milliseconds are spent by busy waiting. Do not use it where a longer sleep does no harm.
     *
     * @param nanos time in nanoseconds; there is no wait if it is not positive
     */
    public static void precise(long nanos) {
        long start = System.nanoTime();
        long left = nanos;
        while (left > 0 && !Thread.currentThread().isInterrupted()) {
            if (left > SLEEP_TOLERANCE) {
                try {
                    TimeUnit.NANOSECONDS.sleep(left - SLEEP_TOLERANCE);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            } else {
                Thread.yield();
            }
            left = nanos - (System.nanoTime() - start);
        }
    }
}
