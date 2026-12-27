/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.debugger;

import net.emustudio.emulib.plugin.cpu.DecodedInstruction;

import javax.annotation.concurrent.Immutable;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Debugger hooks of a CPU. A CPU plugin supports debugging when its plugin class implements this interface.
 * <p>
 * The plugin defines its own expression names and functions. emuStudio uses them for breakpoint conditions and
 * watches, and attaches an {@link Observer} to follow execution. {@link DebuggingSupport} implements this interface
 * for most CPUs.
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
        Value display();
    }

    /** Formatted expression value. Alternative formats are plain text. */
    @Immutable
    final class Value {
        public final String text;
        public final List<Format> formats;
        /** True if the value differs from the previous {@link Expression#display()} of the same expression. */
        public final boolean changed;

        public Value(String text, List<Format> formats, boolean changed) {
            this.text = text;
            this.formats = List.copyOf(formats);
            this.changed = changed;
        }

        @Immutable
        public static final class Format {
            public final String label, text;

            public Format(String label, String text) {
                this.label = label;
                this.text = text;
            }
        }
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
        default void afterBlock(Block block) {
            throw new UnsupportedOperationException("Instruction batching is not supported");
        }

        /** Reports a debugging failure, for example a failed snapshot. The CPU keeps running. */
        default void failed(String message) { }
    }

    /**
     * Instructions and transitions executed in a block. It reports only what actually ran; nothing is inferred.
     * Every transition starts at an instruction of the block, and the block includes the transition from its last
     * instruction to the next PC.
     */
    @Immutable
    final class Block {
        private final List<DecodedInstruction> instructions;
        private final List<Transition> transitions;
        private final int lastAddress;
        private final int nextAddress;

        public Block(List<DecodedInstruction> instructions, List<Transition> transitions, int lastAddress, int nextAddress) {
            this.instructions = List.copyOf(instructions);
            this.transitions = List.copyOf(transitions);
            if (this.instructions.isEmpty()) throw new IllegalArgumentException("Executed block must contain instructions");
            Set<Integer> addresses = new HashSet<>();
            this.instructions.forEach(instruction -> addresses.add(instruction.address()));
            if (!addresses.contains(lastAddress))
                throw new IllegalArgumentException("Last executed address must be present in the block");
            if (this.transitions.stream().anyMatch(transition -> !addresses.contains(transition.from)))
                throw new IllegalArgumentException("Transition sources must be present in the block");
            if (this.transitions.stream().noneMatch(transition -> transition.from == lastAddress && transition.to == nextAddress))
                throw new IllegalArgumentException("Executed block must include its final transition");
            this.lastAddress = lastAddress;
            this.nextAddress = nextAddress;
        }

        public List<DecodedInstruction> instructions() { return instructions; }
        public List<Transition> transitions() { return transitions; }
        /** Address of the instruction that ran last, whatever the order of {@link #instructions()}. */
        public int lastAddress() { return lastAddress; }
        /** PC after the block. */
        public int nextAddress() { return nextAddress; }

        /** An observed jump or fall-through from one address to another. */
        @Immutable
        public static final class Transition {
            private final int from;
            private final int to;

            public Transition(int from, int to) {
                this.from = from;
                this.to = to;
            }

            public int from() { return from; }
            public int to() { return to; }

            @Override public boolean equals(Object value) {
                if (!(value instanceof Transition)) return false;
                Transition other = (Transition) value;
                return from == other.from && to == other.to;
            }

            @Override public int hashCode() { return 31 * from + to; }
        }
    }
}
