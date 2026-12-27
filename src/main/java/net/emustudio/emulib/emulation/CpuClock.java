/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.emulation;

import net.jcip.annotations.ThreadSafe;

import java.util.Arrays;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * Keeps an emulated CPU at its target frequency, and measures the frequency it really reached.
 * <p>
 * The execution thread calls {@link #start()} when a run begins, {@link #addCycles(long)} after every instruction or
 * batch of instructions, and {@link #stop()} when the run ends. If the CPU is ahead of real time, {@code addCycles}
 * waits. The wait can be longer than needed, by about a millisecond; the CPU then runs without waiting until it catches
 * up, so the average frequency is exact. If the host is too slow, or was suspended, the CPU does not catch up a delay
 * longer than {@value #MAX_DELAY_MILLIS} ms.
 * <p>
 * Outside of a run, such as when the user executes a single instruction, {@code addCycles} only calls the listeners.
 * <p>
 * CPU plugins which extend {@code AbstractCPU} use the clock it provides.
 */
@ThreadSafe
public final class CpuClock {
    private static final int MAX_DELAY_MILLIS = 100;

    private static final long MAX_DELAY = TimeUnit.MILLISECONDS.toNanos(MAX_DELAY_MILLIS);
    private static final long MIN_WAIT = TimeUnit.MILLISECONDS.toNanos(1);
    private static final long MAX_SLEEP = TimeUnit.MILLISECONDS.toNanos(5);
    private static final long MEASURED_TIME = TimeUnit.MILLISECONDS.toNanos(250);

    // System time is read once per this number of cycles, because reading it after every instruction is slow
    private static final double CHECKS_PER_MILLISECOND = 4;
    private static final long UNLIMITED_CHECK_CYCLES = 10_000;

    private static final PassedCyclesListener[] NO_LISTENERS = new PassedCyclesListener[0];

    private volatile double targetKHz;
    private volatile double measuredKHz = Double.NaN;
    private volatile boolean running;
    private volatile PassedCyclesListener[] listeners = NO_LISTENERS;

    // The rest is used only by the execution thread
    private double currentKHz;          // the frequency used for the values below
    private long checkCycles;
    private long uncheckedCycles;       // since the last check
    private long startNanos;            // the CPU should have executed "pacedCycles" since this time
    private long pacedCycles;
    private long measureStartNanos;
    private long measuredCycles;

    /**
     * Creates a clock with a target frequency.
     *
     * @param targetKHz frequency in kHz, which is also the number of cycles per millisecond
     * @throws IllegalArgumentException if the frequency is not positive
     */
    public CpuClock(double targetKHz) {
        setTargetFrequencyKHz(targetKHz);
    }

    /**
     * Creates a clock which never waits. It only measures the frequency and calls listeners.
     *
     * @return clock with infinite target frequency
     */
    public static CpuClock unlimited() {
        return new CpuClock(Double.POSITIVE_INFINITY);
    }

    /**
     * Changes the target frequency. Any thread can call it. It takes effect immediately, even during a wait.
     *
     * @param targetKHz frequency in kHz; {@link Double#POSITIVE_INFINITY} means unlimited
     * @throws IllegalArgumentException if the frequency is not positive
     */
    public void setTargetFrequencyKHz(double targetKHz) {
        if (!(targetKHz > 0)) {
            throw new IllegalArgumentException("CPU frequency must be positive, but is " + targetKHz + " kHz");
        }
        this.targetKHz = targetKHz;
    }

    /**
     * Returns the target frequency.
     *
     * @return frequency in kHz; {@link Double#POSITIVE_INFINITY} means unlimited
     */
    public double getTargetFrequencyKHz() {
        return targetKHz;
    }

    /**
     * Returns the frequency reached in the current run. It is updated about four times a second. Any thread can call it.
     *
     * @return frequency in kHz, or NaN if the CPU is not running or has just started
     */
    public double getMeasuredFrequencyKHz() {
        return measuredKHz;
    }

    /**
     * Begins a run. The execution thread must call it before the first instruction.
     */
    public void start() {
        long now = System.nanoTime();
        measuredKHz = Double.NaN;
        measureStartNanos = now;
        measuredCycles = 0;
        restart(targetKHz, now);
        running = true;
    }

    /**
     * Ends a run. Any thread can call it, for example to end a wait in {@link #addCycles(long)} when the user pauses the
     * emulation.
     */
    public void stop() {
        running = false;
        measuredKHz = Double.NaN;
    }

    /**
     * Adds executed cycles, calls the listeners and waits if the CPU is ahead of real time. Only the execution thread can
     * call it.
     *
     * @param cycles number of cycles since the previous call
     */
    public void addCycles(long cycles) {
        for (PassedCyclesListener listener : listeners) {
            listener.passedCycles(cycles);
        }
        if (!running) {
            return;
        }
        uncheckedCycles += cycles;
        if (uncheckedCycles >= checkCycles || currentKHz != targetKHz) {
            check();
        }
    }

    /**
     * Adds a listener of executed cycles. Any thread can call it.
     *
     * @param listener listener; an exception it throws ends the run
     */
    public synchronized void addPassedCyclesListener(PassedCyclesListener listener) {
        Objects.requireNonNull(listener);
        PassedCyclesListener[] added = Arrays.copyOf(listeners, listeners.length + 1);
        added[listeners.length] = listener;
        listeners = added;
    }

    /**
     * Removes a listener of executed cycles. Any thread can call it.
     *
     * @param listener listener; nothing happens if it is not registered
     */
    public synchronized void removePassedCyclesListener(PassedCyclesListener listener) {
        int index = Arrays.asList(listeners).indexOf(listener);
        if (index >= 0) {
            PassedCyclesListener[] rest = Arrays.copyOf(listeners, listeners.length - 1);
            System.arraycopy(listeners, index + 1, rest, index, rest.length - index);
            listeners = rest;
        }
    }

    private void check() {
        long now = System.nanoTime();
        pacedCycles += uncheckedCycles;
        measuredCycles += uncheckedCycles;
        uncheckedCycles = 0;

        if (currentKHz != targetKHz) {
            restart(targetKHz, now);
        } else if (currentKHz != Double.POSITIVE_INFINITY) {
            now = keepPace(now);
        }
        measure(now);
    }

    private long keepPace(long now) {
        long emulatedNanos = (long) (pacedCycles / currentKHz * 1_000_000);
        long ahead = emulatedNanos - (now - startNanos);
        if (ahead < -MAX_DELAY) {
            restart(currentKHz, now);
        }
        while (ahead >= MIN_WAIT && running && currentKHz == targetKHz) {
            try {
                TimeUnit.NANOSECONDS.sleep(Math.min(ahead, MAX_SLEEP));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return System.nanoTime();
            }
            now = System.nanoTime();
            ahead = emulatedNanos - (now - startNanos);
        }
        return now;
    }

    private void measure(long now) {
        long elapsed = now - measureStartNanos;
        if (elapsed >= MEASURED_TIME) {
            measuredKHz = measuredCycles * 1_000_000.0 / elapsed;
            measureStartNanos = now;
            measuredCycles = 0;
            if (!running) {
                measuredKHz = Double.NaN; // stop() was called in the meantime
            }
        }
    }

    private void restart(double targetKHz, long now) {
        currentKHz = targetKHz;
        startNanos = now;
        pacedCycles = 0;
        uncheckedCycles = 0;
        checkCycles = targetKHz == Double.POSITIVE_INFINITY
                ? UNLIMITED_CHECK_CYCLES
                : (long) Math.max(1, targetKHz / CHECKS_PER_MILLISECOND);
    }
}
