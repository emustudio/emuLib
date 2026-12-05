/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.cpu;

import net.emustudio.emulib.plugin.Context;

import javax.annotation.concurrent.ThreadSafe;

/**
 * CPU context can be used by plugins which are connected to CPU.
 * <p>
 * Custom CPU contexts can extend the runtime functionality accessible to plugins. Plugins which need the specific
 * CPU contexts, should declare a dependency on the CPU plugin.
 */
@SuppressWarnings("unused")
@ThreadSafe
public interface CPUContext extends Context {
    /** Current CPU run state. */
    CPU.RunState getRunState();

    /** Current instruction address, or -1 when unavailable. */
    int getInstructionLocation();

    /** Measured execution frequency in kHz, or NaN when unavailable. */
    float getCpuFrequencyKhz();

    /**
     * Registers execution notifications. Callbacks may run outside Swing.
     */
    void addCPUListener(CPUListener listener);

    /**
     * Removes a listener when its view or plugin is disposed.
     */
    void removeCPUListener(CPUListener listener);

    /**
     * Callbacks must not wait for machine commands. Dispatch Swing updates onto its event thread.
     */
    interface CPUListener {
        void runStateChanged(CPU.RunState runState);

        void internalStateChanged();
    }

    /**
     * Determine whether this CPU supports interrupts.
     *
     * @return true, if interrupts are supported, false otherwise
     */
    default boolean isInterruptSupported() {
        return false;
    }

    /**
     * Send interrupt signal to the CPU.
     *
     * @param data data bus
     */
    default void signalInterrupt(byte[] data) {

    }

    /**
     * Get CPU frequency in kHz
     *
     * @return CPU frequency in kHz or 0 if it is not supported
     */
    default int getCPUFrequency() {
        return 0;
    }

    /**
     * Determines if this CPU context supports providing passed cycles
     *
     * @return true if passed cycles is supported by this CPU; false otherwise
     */
    boolean isPassedCyclesSupported();

    /**
     * Adds passed cycles listener
     *
     * @param passedCyclesListener passed cycles listener
     */
    void addPassedCyclesListener(PassedCyclesListener passedCyclesListener);

    /**
     * Removes given passed cycles listener
     *
     * @param passedCyclesListener passed cycles listener
     */
    void removePassedCyclesListener(PassedCyclesListener passedCyclesListener);

    /**
     * Listener for passed CPU cycles
     */
    interface PassedCyclesListener {

        /**
         * Notifies the context that CPU has executed given number of cycles.
         * Consumer is responsible for handling overflows.
         *
         * @param cyclesDelta cycles that were executed (delta from the last call)
         */
        void passedCycles(long cyclesDelta);

        /**
         * Notifies the context that CPU advanced passive memory-bus cycles at {@code address}.
         * <p>
         * The CPU core already accounts for the base elapsed T-states. Implementations may use
         * {@code address} to model machine-specific side effects such as contention. Default
         * implementation ignores the address and forwards only the elapsed cycles.
         *
         * @param address address currently driven on the bus
         * @param cycles  elapsed passive memory-bus cycles
         */
        default void passedCycles(int address, int cycles) {
            passedCycles((long) cycles);
        }
    }

}
