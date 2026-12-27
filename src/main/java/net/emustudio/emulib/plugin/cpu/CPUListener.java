/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.cpu;

/**
 * Listener of the state of a CPU.
 * <p>
 * The thread which changed the state, usually the emulation thread, calls the listener. The listener must return quickly and
 * must not wait for another thread. If a listener changes the state, all listeners get the new state after it returns.
 */
public interface CPUListener {

    /**
     * Called when the CPU has started, paused or stopped.
     *
     * @param state new state
     */
    default void runStateChanged(CPU.RunState state) {
    }

    /**
     * Called when registers, flags or the address of the next instruction could have changed: after an instruction executed
     * alone, at the end of a run, after a reset, and after a change by the user. It is not called during a run.
     */
    default void internalStateChanged() {
    }
}
