/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.emulation;

/**
 * Receives the number of executed CPU cycles. Devices use it to measure emulated time.
 */
@FunctionalInterface
public interface PassedCyclesListener {

    /**
     * Called on the emulation thread, usually after every instruction, so it must be fast.
     *
     * @param cycles cycles executed since the previous call
     */
    void passedCycles(long cycles);
}
