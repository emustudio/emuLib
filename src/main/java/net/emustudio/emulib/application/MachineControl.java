/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application;

import net.emustudio.emulib.plugin.cpu.CPU;

import java.util.concurrent.CompletableFuture;

/**
 * Controls the virtual computer. It is available to any plugin; for example, a front panel can start and stop the CPU.
 *
 * <h2>Order</h2>
 * All commands, from all plugins and from the user, go to a single queue and are executed one by one, in the order in which
 * they were called. {@link #start()} is finished when the CPU begins to run, so the following {@link #pause()} does not
 * wait for the end of the program.
 *
 * <h2>Threads</h2>
 * Any thread can call the commands, and they return at once. emuStudio owns the emulation thread, which executes
 * instructions. The returned future completes when the command is finished, or it fails:
 * <ul>
 *     <li>with {@link IllegalStateException} if the command is not possible in the current state, or if the computer is not
 *     initialized yet or is being closed,</li>
 *     <li>with the exception which a plugin has thrown.</li>
 * </ul>
 * Cancelling the future does not cancel the command. The emulation thread, which also calls contexts of devices and
 * memories, must not wait for the future, because it would wait for itself.
 */
public interface MachineControl {

    /**
     * Returns the state of the computer.
     * <p>
     * It can differ from {@link net.emustudio.emulib.plugin.cpu.CPUContext#getRunState()}: if emuStudio executes one
     * instruction after another with a delay, the computer is running all the time.
     *
     * @return current state
     */
    CPU.RunState getRunState();

    /**
     * Adds a listener of the state of the computer.
     *
     * @param listener listener
     */
    void addRunStateListener(RunStateListener listener);

    /**
     * Removes a listener of the state of the computer.
     *
     * @param listener listener; nothing happens if it is not registered
     */
    void removeRunStateListener(RunStateListener listener);

    /**
     * Starts the emulation. The computer must be paused, which means {@link CPU.RunState#STATE_STOPPED_BREAK}.
     *
     * @return future which completes when the CPU begins to run
     */
    CompletableFuture<Void> start();

    /**
     * Pauses the emulation. If the computer is not running, nothing happens.
     *
     * @return future which completes when the CPU has finished the current instruction
     */
    CompletableFuture<Void> pause();

    /**
     * Executes one instruction. The computer must be paused.
     *
     * @return future which completes after the instruction
     */
    CompletableFuture<Void> step();

    /**
     * Stops the emulation. It cannot go on without a reset. If the computer is already stopped, nothing happens.
     *
     * @return future which completes when the CPU has finished the current instruction
     */
    CompletableFuture<Void> stop();

    /**
     * Sets the address where the CPU starts after the next {@link #reset()} and all later ones. Until then, nothing
     * changes. A memory calls it when the user loads a memory image which has an entry point. A
     * {@link net.emustudio.emulib.plugin.compiler.ProgramLoader} does not need it, because emuStudio uses the entry point
     * of the compiled program.
     * <p>
     * It is not a command, so it takes effect at once and does not go to the queue. The last call wins.
     *
     * @param address address of the first instruction, in the address space of the CPU; it is 0 at first
     */
    void setProgramStart(int address);

    /**
     * Resets the CPU, the memory and all devices. A running CPU is stopped first. The computer is then paused, and it will
     * start at the address given to {@link #setProgramStart(int)}.
     *
     * @return future which completes after the reset
     */
    CompletableFuture<Void> reset();

    /**
     * Resets only the CPU. A running CPU is stopped first. The computer is then paused. The address is used only once; it
     * does not change where {@link #reset()} starts the CPU.
     *
     * @param address address of the first instruction
     * @return future which completes after the reset
     */
    CompletableFuture<Void> resetCpu(int address);

    /**
     * Resets all devices, but not the CPU and memory. The computer must not be running.
     *
     * @return future which completes after the reset
     */
    CompletableFuture<Void> resetDevices();
}
