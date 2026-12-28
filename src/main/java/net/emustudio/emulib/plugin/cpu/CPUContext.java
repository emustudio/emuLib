/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.cpu;

import net.emustudio.emulib.emulation.PassedCyclesListener;
import net.emustudio.emulib.plugin.Context;

/**
 * Basic context of a CPU. A CPU plugin usually extends it with its own methods, for example for attaching devices to ports
 * and for interrupts.
 * <p>
 * All methods can be called from any thread. While the CPU is running, returned values can be out of date.
 */
public interface CPUContext extends Context {

    /**
     * Returns the state of the CPU.
     *
     * @return state
     */
    CPU.RunState getRunState();

    /**
     * Returns the address of the next instruction.
     *
     * @return address
     */
    int getInstructionLocation();

    /**
     * Returns the decoder of instructions.
     *
     * @return decoder, always the same
     */
    Decoder getDecoder();

    /**
     * Returns the speed which the CPU tries to keep.
     *
     * @return frequency in kHz; {@link Double#POSITIVE_INFINITY} means unlimited, and NaN means that the speed of the CPU
     * cannot be set
     */
    double getTargetFrequencyKHz();

    /**
     * Changes the speed of the CPU, for example when the program asks a device for it. It takes effect at once, even if the
     * CPU is running. Unlike a change made by the user, it is not saved to settings.
     *
     * @param kHz frequency in kHz; {@link Double#POSITIVE_INFINITY} means unlimited
     * @throws IllegalArgumentException      if the frequency is not positive, or the CPU does not allow it
     * @throws UnsupportedOperationException if the speed of the CPU cannot be set, see {@link #getTargetFrequencyKHz()}
     */
    void setTargetFrequencyKHz(double kHz);

    /**
     * Returns the speed which the CPU really has.
     *
     * @return frequency in kHz, or NaN if it is not known, for example because the CPU is not running
     */
    double getMeasuredFrequencyKHz();

    /**
     * Tells whether the CPU counts cycles.
     *
     * @return true if {@link PassedCyclesListener} is called
     */
    boolean isPassedCyclesSupported();

    /**
     * Adds a listener of the state of the CPU.
     *
     * @param listener listener
     */
    void addCPUListener(CPUListener listener);

    /**
     * Removes a listener of the state of the CPU.
     *
     * @param listener listener; nothing happens if it is not registered
     */
    void removeCPUListener(CPUListener listener);

    /**
     * Adds a listener of executed cycles. The emulation thread calls it after every instruction, so it must be fast.
     *
     * @param listener listener
     */
    void addPassedCyclesListener(PassedCyclesListener listener);

    /**
     * Removes a listener of executed cycles.
     *
     * @param listener listener; nothing happens if it is not registered
     */
    void removePassedCyclesListener(PassedCyclesListener listener);
}
