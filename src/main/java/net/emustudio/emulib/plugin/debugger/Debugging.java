/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.debugger;

import net.emustudio.emulib.plugin.cpu.DecodedInstruction;

import javax.annotation.concurrent.Immutable;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Debugger hooks of a CPU. A CPU plugin supports debugging when its plugin class implements this interface.
 * <p>
 * The plugin defines its own expression names and functions. emuStudio uses them for breakpoint conditions and
 * watches, and attaches an {@link Observer} to follow execution.
 */
public interface Debugging {

    /** How much the CPU records for each step. Each level includes the previous one and costs more. */
    enum Capture {
        /** Decoded instruction and resulting PC. Only this level allows {@link Observer#afterBlock}. */
        INSTRUCTION,
        /** Also tracks guest memory and I/O accesses, so expressions can test what the step read or wrote. */
        ACCESSES,
        /**
         * Also passes a {@link StepView} snapshot to {@link Observer#afterStep}.
         * If taking the snapshot fails, the level drops to {@code ACCESSES}.
         */
        FULL
    }

    /**
     * Compiles an expression written in this machine's syntax. Evaluating it never changes the machine.
     *
     * @throws IllegalArgumentException if the expression is invalid
     */
    Expression compile(String source);

    /** Returns plain-text help for the expression syntax, names, and functions of this machine. */
    String getExpressionsHelp();

    /**
     * Attaches the observer at the given capture level. Only one observer can be attached at a time.
     * Close the returned handle to detach it.
     */
    AutoCloseable observe(Observer observer, Capture capture);

    /** Compiled expression, evaluated against the current machine state. */
    interface Expression {
        /** Evaluates the expression as a condition. */
        boolean test();

        /** Evaluates the expression and formats the value for display. */
        ValueView display();
    }

    /** Result of one execution attempt. The CPU leaves a value empty instead of guessing it. */
    @Immutable
    final class Step {
        private final boolean completed;
        private final Optional<DecodedInstruction> instruction;
        private final OptionalInt nextAddress;
        private final Optional<StepView> capture;

        public Step(boolean completed, Optional<DecodedInstruction> instruction, OptionalInt nextAddress,
                    Optional<StepView> capture) {
            this.completed = completed;
            this.instruction = Objects.requireNonNull(instruction);
            this.nextAddress = Objects.requireNonNull(nextAddress);
            this.capture = Objects.requireNonNull(capture);
        }

        /** False if the step faulted. */
        public boolean completed() { return completed; }

        /** Instruction as decoded before it ran. Empty for an interrupt-only step or when decoding failed. */
        public Optional<DecodedInstruction> instruction() { return instruction; }

        /** PC after the step. */
        public OptionalInt nextAddress() { return nextAddress; }

        /** Snapshot of the step, present only at the {@link Capture#FULL} level. */
        public Optional<StepView> capture() { return capture; }
    }

    /** Follows execution. The CPU calls these methods on its execution thread. */
    interface Observer {
        /** Called before each step. Return true to stop before the step changes the machine. */
        boolean beforeStep();

        /** Called after each step, including a failed one. Return true to stop after it. */
        boolean afterStep(Step step);

        /**
         * Return true to let the CPU report several instructions in one {@link #afterBlock} call instead of calling
         * {@link #afterStep} for each. The CPU asks after {@link #beforeStep}, only at the {@link Capture#INSTRUCTION}
         * level. Instructions inside a block get no callbacks, so return true only when no stop is needed there.
         * Returning true requires overriding {@link #afterBlock}.
         */
        default boolean canBatchInstructions() { return false; }

        /**
         * Receives the instructions and transitions of a block, after {@link #canBatchInstructions} returned true.
         * The block is not an ordered trace. Facts already reported to this observer may be left out, so accumulate
         * them. Every block includes its last instruction and the transition to the next PC.
         */
        default void afterBlock(ExecutedBlock block) {
            throw new UnsupportedOperationException("Instruction batching is not supported");
        }

        /** Reports a debugging failure, for example a failed snapshot. The CPU keeps running. */
        default void failed(String message) { }
    }
}
