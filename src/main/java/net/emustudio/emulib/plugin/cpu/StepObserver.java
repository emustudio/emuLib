/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.cpu;

/**
 * Learns about every executed instruction, so that emuStudio can record what a program did.
 * <p>
 * Only emuStudio implements it, see {@link CPU#setStepObserver(StepObserver)}. The CPU calls it on the emulation thread and
 * waits until it returns, so all methods must be fast. An observer which throws an exception is not called again; the
 * program goes on.
 * <p>
 * The observer does not learn about writes to memory; a
 * {@link net.emustudio.emulib.plugin.memory.MemoryListener} does.
 */
public interface StepObserver {

    /**
     * The CPU is going to execute an instruction or to accept an interrupt. Registers and memory have not changed yet.
     *
     * @param address address of the instruction
     */
    void beforeStep(int address);

    /**
     * The instruction read a memory cell. Bytes of the instruction itself are not reported.
     *
     * @param address address of the cell
     * @param value   value of the cell
     */
    void read(int address, Object value);

    /**
     * The instruction read a value from a device.
     *
     * @param source  what was read, for example {@code port}
     * @param address where the value was read, for example a port number
     * @param value   value
     */
    void input(String source, int address, Object value);

    /**
     * The instruction wrote a value to a device.
     *
     * @param source  what was written, for example {@code port}
     * @param address where the value was written, for example a port number
     * @param value   value
     */
    void output(String source, int address, Object value);

    /**
     * The CPU accepted an interrupt instead of executing an instruction.
     *
     * @param description description for users, for example {@code RST 7}
     */
    void interrupt(String description);

    /**
     * The instruction ended. It is called after every {@link #beforeStep(int)}, even if the instruction failed.
     *
     * @param nextAddress address of the next instruction
     * @param cycles      number of cycles; 0 if the CPU does not count them
     * @param state       {@link CPU.RunState#STATE_RUNNING} if the CPU can go on, otherwise the reason why it stopped
     */
    void afterStep(int nextAddress, long cycles, CPU.RunState state);
}
