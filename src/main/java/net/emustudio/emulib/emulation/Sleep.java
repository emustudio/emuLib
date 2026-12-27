/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.emulation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Precise sleeping on all platforms (Linux, Windows, Mac).
 * <p>
 * The precision of {@code Thread.sleep()} differs between machines, so it is measured when this class is loaded. It takes
 * at least {@value #MEASURED_SLEEPS} ms.
 */
public final class Sleep {
    private static final Logger LOGGER = LoggerFactory.getLogger(Sleep.class);
    private static final int MEASURED_SLEEPS = 600;

    /**
     * Average duration of {@code Thread.sleep(1)} on this machine, in nanoseconds.
     */
    public static final long SLEEP_PRECISION = measurePrecision();

    private Sleep() {
    }

    /**
     * Sleeps for the given time, more precisely than {@code Thread.sleep} or {@code LockSupport.parkNanos}. It never
     * returns early, unless the thread is interrupted; then it returns at once and the thread stays interrupted.
     * <p>
     * It sleeps by milliseconds while more than {@link #SLEEP_PRECISION} is left. The rest is spent by busy waiting, so
     * one core of the host is fully used for that time. The operating system can still take the core away from the thread
     * if the host is overloaded. See
     * <a href="https://andy-malakov.blogspot.com/2010/06/alternative-to-threadsleep.html">alternative to Thread.sleep</a>.
     *
     * @param nanos time in nanoseconds; there is no wait if it is not positive
     */
    public static void precise(long nanos) {
        long start = System.nanoTime();
        long left = nanos;
        while (left > 0 && !Thread.currentThread().isInterrupted()) {
            waitPart(left);
            left = nanos - (System.nanoTime() - start);
        }
    }

    /**
     * Loads this class. It is for classes which must not start the measurement in the middle of their work.
     */
    static void load() {
    }

    /**
     * Does one step of precise waiting. The caller repeats it until no time is left. An interrupt is kept.
     *
     * @param left how many nanoseconds are left
     */
    static void waitPart(long left) {
        if (left > SLEEP_PRECISION) {
            try {
                Thread.sleep(1);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        } else if (left > SLEEP_PRECISION / 2) {
            Thread.onSpinWait();
        }
        // Yielding the core at the end would be imprecise: a busy host returns it milliseconds later
    }

    private static long measurePrecision() {
        boolean interrupted = false;
        long start = System.nanoTime();
        for (int i = 0; i < MEASURED_SLEEPS; i++) {
            try {
                Thread.sleep(1);
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }
        long precision = (System.nanoTime() - start) / MEASURED_SLEEPS;
        if (interrupted) {
            Thread.currentThread().interrupt();
        }
        LOGGER.debug("Sleep precision: {} ns", precision);
        return precision;
    }
}
