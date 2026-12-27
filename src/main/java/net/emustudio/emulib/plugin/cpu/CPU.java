/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.cpu;

import net.emustudio.emulib.plugin.Plugin;

/**
 * Main interface of a CPU plugin. Only emuStudio calls it; other plugins use {@link CPUContext}, and
 * {@link net.emustudio.emulib.application.MachineControl} to start and stop the CPU.
 * <p>
 * {@link AbstractCPU} implements most of it.
 *
 * <h2>Threads</h2>
 * emuStudio owns the emulation thread. It calls {@link #run()} and {@link #step()} there, and never at the same time.
 * {@link #pause()}, {@link #stop()}, {@link #setTargetFrequencyKHz(double)} and {@link #setStepObserver(StepObserver)} can be
 * called from any thread.
 */
public interface CPU extends Plugin {

    /**
     * State of a CPU.
     */
    enum RunState {
        /**
         * The CPU was stopped by the program or by the user. It must be reset before it can run again.
         */
        STATE_STOPPED_NORMAL("stopped"),
        /**
         * The CPU is paused. It can go on.
         */
        STATE_STOPPED_BREAK("breakpoint"),
        /**
         * The CPU used an address which does not exist. It must be reset before it can run again.
         */
        STATE_STOPPED_ADDR_FALLOUT("stopped (address fallout)"),
        /**
         * The CPU could not execute an instruction. It must be reset before it can run again.
         */
        STATE_STOPPED_BAD_INSTR("stopped (instruction fallout)"),
        /**
         * The CPU executes instructions.
         */
        STATE_RUNNING("running");

        private final String name;

        RunState(String name) {
            this.name = name;
        }

        /**
         * Returns the name of the state for users.
         *
         * @return name
         */
        @Override
        public String toString() {
            return name;
        }
    }

    /**
     * Executes instructions in the calling thread until the CPU stops or is paused, or until the next instruction has a
     * breakpoint. The first instruction is executed even if it has a breakpoint, so a paused program can go on. If the CPU is
     * paused or stopped before the first instruction, for example by a listener, nothing is executed.
     * <p>
     * Nothing happens if the CPU is not in the state {@link RunState#STATE_STOPPED_BREAK}.
     *
     * @return state after the run, never {@link RunState#STATE_RUNNING}
     */
    RunState run();

    /**
     * Executes one instruction in the calling thread.
     * <p>
     * Nothing happens if the CPU is not in the state {@link RunState#STATE_STOPPED_BREAK}.
     *
     * @return state after the instruction, never {@link RunState#STATE_RUNNING}
     */
    RunState step();

    /**
     * Asks a running CPU to pause after the current instruction. It returns at once. Nothing happens if the CPU is not
     * running.
     */
    void pause();

    /**
     * Asks a running CPU to stop after the current instruction. It returns at once. A paused CPU stops immediately.
     */
    void stop();

    /**
     * Resets the CPU. The next state is {@link RunState#STATE_STOPPED_BREAK}.
     *
     * @param address address of the first instruction
     * @throws IllegalStateException if the CPU is running
     */
    void reset(int address);

    /**
     * Sets the address of the next instruction. Nothing else changes.
     *
     * @param address address from 0 to {@link #getAddressSpaceSize()} - 1
     * @throws IllegalArgumentException if the address is out of range
     * @throws IllegalStateException    if the CPU is running
     */
    void setInstructionLocation(int address);

    /**
     * Returns the number of addresses the CPU can use. The memory can be smaller.
     *
     * @return size of the address space
     */
    int getAddressSpaceSize();

    /**
     * Tells whether the CPU stops at annotations of the kind
     * {@link net.emustudio.emulib.application.annotations.Annotations.Kind#BREAKPOINT}.
     *
     * @return true if breakpoints are supported
     */
    boolean isBreakpointSupported();

    /**
     * Changes the speed of the CPU. It takes effect at once, even if the CPU is running, and the CPU remembers it.
     *
     * @param kHz frequency in kHz; {@link Double#POSITIVE_INFINITY} means unlimited
     * @throws IllegalArgumentException      if the frequency is not positive, or the CPU does not allow it
     * @throws UnsupportedOperationException if the CPU does not support it, see
     *                                       {@link CPUContext#getTargetFrequencyKHz()}
     */
    void setTargetFrequencyKHz(double kHz);

    /**
     * Sets the observer of executed instructions, or removes it. It takes effect between two instructions, even if the CPU is
     * running. There is only one observer. Any thread can call it.
     * <p>
     * An observed CPU is slower.
     *
     * @param observer observer, or null for none
     */
    void setStepObserver(StepObserver observer);
}
