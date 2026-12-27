/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application;

import net.emustudio.emulib.plugin.cpu.CPU;

/**
 * Listener of the state of the computer.
 *
 * @see MachineControl#addRunStateListener(RunStateListener)
 */
@FunctionalInterface
public interface RunStateListener {

    /**
     * Called when the state has changed. It must return quickly, because it can be called by the emulation thread.
     *
     * @param state new state
     */
    void runStateChanged(CPU.RunState state);
}
