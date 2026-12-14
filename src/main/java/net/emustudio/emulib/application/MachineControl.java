/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application;

import net.emustudio.emulib.plugin.cpu.CPU;

import javax.annotation.concurrent.ThreadSafe;
import java.util.concurrent.CompletableFuture;

/**
 * Controls CPU execution and schedules device operations on a virtual computer.
 *
 * <p>Plugins access these controls through their {@link ApplicationApi#getMachineControl()}. Commands are accepted
 * after the virtual computer finishes initialization and until shutdown begins.
 *
 * <p>Commands run asynchronously. A command's future completes exceptionally if the host rejects
 * the command or the operation fails. While control is unavailable, commands fail with
 * {@link IllegalStateException}. Cancelling a future may leave its command scheduled or running.
 * Use the appropriate executor for continuations that update the user interface.
 */
@ThreadSafe
public interface MachineControl {

    /** Control for an unavailable virtual computer. */
    MachineControl UNAVAILABLE = new MachineControl() {
        @Override
        public CPU.RunState getRunState() {
            return null;
        }

        @Override
        public boolean isBusy() {
            return false;
        }

        @Override
        public boolean isTimedRunning() {
            return false;
        }

        @Override
        public CompletableFuture<CPU.RunState> start() {
            return unavailableCommand();
        }

        @Override
        public CompletableFuture<CPU.RunState> pause() {
            return unavailableCommand();
        }

        @Override
        public CompletableFuture<CPU.RunState> step() {
            return unavailableCommand();
        }

        @Override
        public CompletableFuture<CPU.RunState> resetCpu(int location) {
            return unavailableCommand();
        }

        @Override
        public CompletableFuture<Void> resetDevices() {
            return unavailableCommand();
        }

        @Override
        public CompletableFuture<Void> runWhilePaused(Runnable operation) {
            return unavailableCommand();
        }

        private <T> CompletableFuture<T> unavailableCommand() {
            return CompletableFuture.failedFuture(new IllegalStateException("Machine control is unavailable"));
        }
    };

    /**
     * Reports the CPU execution state published by the host.
     *
     * @return the current execution state, or {@code null} when control is unavailable
     */
    CPU.RunState getRunState();

    /**
     * Reports whether a step, edit, or lifecycle operation is occupying the virtual computer.
     * Use {@link #getRunState()} to check for continuous execution.
     *
     * @return {@code true} while a step or edit is in progress or a lifecycle operation is pending,
     *         or {@code false} otherwise, including when control is unavailable
     */
    boolean isBusy();

    /**
     * Reports whether the host is running the CPU by timed single steps.
     *
     * @return {@code true} during timed stepping, including the delay between instructions,
     *         or {@code false} otherwise, including when control is unavailable
     */
    boolean isTimedRunning();

    /**
     * Starts continuous execution. The virtual computer must have an idle CPU in
     * {@link CPU.RunState#STATE_STOPPED_BREAK}.
     *
     * @return a future that completes with {@link CPU.RunState#STATE_RUNNING} when the host schedules the run
     */
    CompletableFuture<CPU.RunState> start();

    /**
     * Requests a pause and cancels timed stepping. If the CPU has already stopped, the existing
     * stop reason is preserved.
     *
     * @return a future that completes with the resulting execution state once execution has stopped
     */
    CompletableFuture<CPU.RunState> pause();

    /**
     * Executes one instruction. The virtual computer must have an idle CPU in
     * {@link CPU.RunState#STATE_STOPPED_BREAK}.
     *
     * @return a future that completes with the resulting execution state after the step
     */
    CompletableFuture<CPU.RunState> step();

    /**
     * Stops execution, cancels timed stepping, and resets only the CPU to the given instruction location.
     *
     * @param location the instruction address to use after reset
     * @return a future that completes with {@link CPU.RunState#STATE_STOPPED_BREAK} after the reset
     */
    CompletableFuture<CPU.RunState> resetCpu(int location);

    /**
     * Resets all configured devices. The virtual computer must be idle with CPU execution paused.
     *
     * @return a future that completes when the device resets finish
     */
    CompletableFuture<Void> resetDevices();

    /**
     * Runs an operation on the virtual computer's execution worker while the CPU is paused.
     * If the virtual computer is busy or the CPU is running, the future fails with
     * {@link IllegalStateException}. Submit any follow-up commands after the future completes.
     *
     * @param operation the non-null operation to run
     * @return a future that completes after the operation returns
     * @throws NullPointerException if the operation is {@code null} and control is available
     */
    CompletableFuture<Void> runWhilePaused(Runnable operation);
}
