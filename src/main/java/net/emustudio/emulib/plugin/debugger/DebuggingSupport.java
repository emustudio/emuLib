/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.debugger;

import net.emustudio.emulib.plugin.cpu.DecodedInstruction;
import net.emustudio.emulib.plugin.cpu.Decoder;
import net.emustudio.emulib.plugin.cpu.InvalidInstructionException;
import net.emustudio.emulib.plugin.memory.MemoryContext;

import javax.annotation.concurrent.NotThreadSafe;
import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Ready-made {@link Debugging} for a CPU plugin. The plugin registers its fields, optionally adds expression
 * functions, and reports each step: {@link #begin}, then accesses, then {@link #end}. This class evaluates
 * expressions, records steps, and passes them to the attached observer.
 * <p>
 * Configure it before the first {@link #observe}. Call the step and access methods only on the CPU execution thread.
 * Observers can attach and detach from any thread.
 */
@NotThreadSafe
public final class DebuggingSupport implements Debugging {
    private static final Logger LOGGER = Logger.getLogger(DebuggingSupport.class.getName());
    private static final String INVALID = "<invalid instruction>", UNAVAILABLE = "<unavailable>";
    private final String machine;
    private final List<String> tapes;
    private final Decoder decoder;
    private final StepView.Recorder recorder;
    private final Handoff handoff;
    private final Map<String, Function<List<Object>, Object>> functions = new HashMap<>();
    private final List<String> functionHelp = new ArrayList<>();
    private String description;
    private MemoryContext<?> memory;
    private UnaryOperator<Value> formatter;
    private volatile Consumer<Boolean> activityChanged = active -> { };
    // Execution thread only.
    private int address, depth;
    private boolean located, tracking;
    private DecodedInstruction instruction;
    private String summary, encoding;

    /**
     * @param machine machine name, used in messages, help, and recorded steps
     * @param accesses how memory accesses are stored; not {@link StepView.AccessFormat#TAPE}
     * @param decoder decodes the instruction at the PC when a step begins; null if the plugin calls {@link #describe}
     */
    public DebuggingSupport(String machine, StepView.AccessFormat accesses, Decoder decoder) {
        this(machine, accesses, List.of(), decoder);
    }

    /**
     * Creates support for a machine whose accesses go to named tapes.
     *
     * @param machine machine name, used in messages, help, and recorded steps
     * @param tapes tape names for {@link #tapeAccess}
     * @param decoder decodes the instruction at the PC when a step begins; null if the plugin calls {@link #describe}
     */
    public DebuggingSupport(String machine, List<String> tapes, Decoder decoder) {
        this(machine, StepView.AccessFormat.TAPE, tapes, decoder);
    }

    private DebuggingSupport(String machine, StepView.AccessFormat format, List<String> tapes, Decoder decoder) {
        this.machine = Objects.requireNonNull(machine);
        this.tapes = List.copyOf(tapes);
        if ((Objects.requireNonNull(format) == StepView.AccessFormat.TAPE) == this.tapes.isEmpty())
            throw new IllegalArgumentException("Tape names belong only to the TAPE access format");
        this.decoder = decoder;
        this.description = machine;
        recorder = new StepView.Recorder(machine, format, this.tapes);
        handoff = new Handoff(this::decode, recorder::before, this::capture, active -> activityChanged.accept(active));
    }

    /**
     * Registers a numeric field: an unsigned 1-, 2- or 4-byte value, or a signed 8-byte value.
     * Field names are case-insensitive in expressions.
     */
    public void register(String name, int width, LongSupplier read) {
        recorder.register(name, width, read);
    }

    /** Registers a 16-bit field made of two registered 1-byte fields. */
    public void registerPair(String name, String high, String low) {
        recorder.registerPair(name, high, low);
    }

    /** Registers a field of any value type. Snapshots show it as text. */
    public void inspect(String name, Supplier<?> read) {
        recorder.inspect(name, read);
    }

    /** Sets the text that starts {@link #getExpressionsHelp()}: names of the fields and examples. */
    public void setDescription(String description) {
        this.description = Objects.requireNonNull(description);
    }

    /** Adds the functions mem, mem16, mem16be, mem32 and mem32be, which peek into the given byte memory. */
    public void addMemoryFunctions(MemoryContext<?> memory) {
        this.memory = Objects.requireNonNull(memory);
    }

    /**
     * Adds an expression function. Names are case-insensitive. A function replaces a built-in one with the same name.
     *
     * @param help one help line, such as {@code "line[number]           Read a line."}
     */
    public void addFunction(String name, String help, Function<List<Object>, Object> function) {
        functions.put(name.toLowerCase(Locale.ROOT), Objects.requireNonNull(function));
        functionHelp.add(Objects.requireNonNull(help));
    }

    /** Changes displayed expression values, for example to add formats specific to the machine. */
    public void setValueFormatter(UnaryOperator<Value> formatter) {
        this.formatter = formatter;
    }

    /**
     * Sets the callback told whether the observer needs memory accesses. It can swap in {@link #instrument} memory.
     * It runs on the thread that attaches or detaches the observer.
     */
    public void onActivityChanged(Consumer<Boolean> callback) {
        activityChanged = Objects.requireNonNull(callback);
    }

    @Override
    public Expression compile(String source) {
        Expression expression = ExpressionParser.parse(source, this::binding, this::function);
        UnaryOperator<Value> format = formatter;
        if (format == null) return expression;
        return new Expression() {
            @Override public boolean test() { return expression.test(); }
            @Override public Value display() { return format.apply(expression.display()); }
        };
    }

    @Override
    public String getExpressionsHelp() {
        List<String> lines = new ArrayList<>(List.of(description, "",
                "reg(\"name\")            Read a named value. Names are case-insensitive."));
        lines.addAll(functionHelp);
        if (memory != null) lines.add(ExpressionParser.memoryHelp());
        if (tapes.isEmpty()) {
            lines.add("read[address]          Was this address read by the step?");
            lines.add("write[address]         Was this address written by the step?");
        }
        lines.add("");
        lines.add(ExpressionParser.syntaxHelp());
        return String.join("\n", lines);
    }

    @Override
    public AutoCloseable observe(Observer observer, Capture capture) {
        return handoff.observe(observer, capture);
    }

    /** True while an observer is attached. */
    public boolean isActive() {
        return handoff.isActive();
    }

    /** True while the observer needs memory accesses. */
    public boolean requiresAccesses() {
        return handoff.requiresAccesses();
    }

    /** True while the observer takes snapshots, so values before writes are worth reading. */
    public boolean isCapturing() {
        return handoff.isCapturing();
    }

    /**
     * Begins a step at the given PC. If it returns false, the observer stopped before the step: do not run it.
     * A call inside a begun step only nests; the outermost {@link #end} reports the step.
     */
    public boolean begin(int address) {
        if (depth > 0) {
            depth++;
            return true;
        }
        this.address = address;
        located = true;
        instruction = null;
        summary = encoding = null;
        recorder.clearAccesses();
        if (!handoff.begin()) return false;
        depth = 1;
        tracking = handoff.requiresAccesses();
        return true;
    }

    /** Ends a step, including a failed one. Returns true if the observer stops after it. */
    public boolean end(boolean completed, int nextAddress) {
        if (depth == 0 || --depth > 0) return false;
        tracking = false;
        return handoff.end(completed, Optional.ofNullable(instruction), OptionalInt.of(nextAddress));
    }

    /**
     * Asks the observer whether the step can run several instructions and report them by {@link #endBlock} instead of
     * {@link #end}. Call it after {@link #begin}.
     */
    public boolean canBatchInstructions() {
        return handoff.canBatchInstructions();
    }

    /** Ends a step allowed by {@link #canBatchInstructions} and reports its instructions. */
    public void endBlock(Block block) {
        depth = 0;
        tracking = false;
        handoff.endBlock(block);
    }

    /** Records a memory access of the current step. */
    public void access(int address, int value, boolean write) {
        if (tracking) recorder.access(address, value, write);
    }

    /** Records a tape access of the current step. A write changes the cell if the values differ. */
    public void tapeAccess(String tape, int address, Object before, Object after, boolean write) {
        if (tracking) recorder.tapeAccess(tape, address, before, after, write, write && !Objects.equals(before, after));
    }

    /** True if the current step accessed the memory address. */
    public boolean accessed(int address, boolean write) {
        return recorder.accessed(address, write);
    }

    /** True if the current step accessed the tape cell. */
    public boolean accessed(String tape, int address, boolean write) {
        return recorder.accessed(tape, address, write);
    }

    /** Describes the current step as an interrupt without an instruction or a program location. */
    public void describeInterrupt(String summary, String encoding) {
        instruction = null;
        this.summary = Objects.requireNonNull(summary);
        this.encoding = Objects.requireNonNull(encoding);
        located = false;
    }

    /**
     * Moves the current step to a new PC and decodes the instruction there, after an interrupt was acknowledged.
     * The summary starts with the prefix.
     */
    public void decodeAt(int address, String prefix) {
        if (!isActive()) return;
        this.address = address;
        located = true;
        decode();
        summary = prefix + (instruction == null ? INVALID : instruction.mnemonic());
        encoding = instruction == null ? UNAVAILABLE : instruction.encoding();
    }

    /**
     * Describes the current step with an instruction decoded after it ran, or null if unknown.
     * It is reported at the address the step began at.
     */
    public void describe(DecodedInstruction executed) {
        instruction = executed == null ? null
                : DecodedInstruction.of(address, executed.length(), executed.mnemonic(), executed.encoding());
    }

    /**
     * Wraps a byte memory so that the current step records each read and write. {@link MemoryContext#peek} is not
     * recorded.
     */
    public MemoryContext<Byte> instrument(MemoryContext<Byte> memory) {
        return new MemoryContext<>() {
            @Override public String getName() { return memory.getName(); }
            @Override public Byte peek(int at) { return memory.peek(at); }
            @Override public Class<Byte> getCellTypeClass() { return memory.getCellTypeClass(); }
            @Override public int getSize() { return memory.getSize(); }
            @Override public void clear() { memory.clear(); }
            @Override public void addMemoryListener(MemoryListener listener) { memory.addMemoryListener(listener); }
            @Override public void removeMemoryListener(MemoryListener listener) { memory.removeMemoryListener(listener); }
            @Override public void setMemoryNotificationsEnabled(boolean enabled) { memory.setMemoryNotificationsEnabled(enabled); }
            @Override public boolean areMemoryNotificationsEnabled() { return memory.areMemoryNotificationsEnabled(); }

            @Override
            public Byte read(int at) {
                Byte value = memory.read(at);
                access(at, value & 255, false);
                return value;
            }

            @Override
            public Byte[] read(int at, int count) {
                Byte[] values = memory.read(at, count);
                for (int i = 0; i < values.length; i++) access(at + i, values[i] & 255, false);
                return values;
            }

            @Override
            public void write(int at, Byte value) {
                memory.write(at, value);
                access(at, value & 255, true);
            }

            @Override
            public void write(int at, Byte[] values, int count) {
                memory.write(at, values, count);
                for (int i = 0; i < count; i++) access(at + i, values[i] & 255, true);
            }
        };
    }

    /**
     * Wraps a memory for decoders and displays. Reads use {@link MemoryContext#peek}. Writes fail. Memory listeners
     * and notification settings go to the wrapped memory.
     *
     * @param location maps each location the way the CPU addresses memory, for example {@code at -> at & 0xFFFF}
     *                 for a 16-bit address bus
     */
    public static <T> MemoryContext<T> readOnly(MemoryContext<T> memory, IntUnaryOperator location) {
        Objects.requireNonNull(location);
        return new MemoryContext<>() {
            @Override public String getName() { return memory.getName(); }
            @Override public int getSize() { return memory.getSize(); }
            @Override public Class<T> getCellTypeClass() { return memory.getCellTypeClass(); }
            @Override public void addMemoryListener(MemoryListener listener) { memory.addMemoryListener(listener); }
            @Override public void removeMemoryListener(MemoryListener listener) { memory.removeMemoryListener(listener); }
            @Override public void setMemoryNotificationsEnabled(boolean enabled) { memory.setMemoryNotificationsEnabled(enabled); }
            @Override public boolean areMemoryNotificationsEnabled() { return memory.areMemoryNotificationsEnabled(); }

            @Override
            public T read(int at) {
                return memory.peek(location.applyAsInt(at));
            }

            @Override
            @SuppressWarnings("unchecked")
            public T[] read(int at, int count) {
                if (count < 0) throw new IndexOutOfBoundsException("Negative count");
                T[] cells = (T[]) Array.newInstance(memory.getCellTypeClass(), count);
                for (int i = 0; i < count; i++) cells[i] = read(at + i);
                return cells;
            }

            @Override public void write(int at, T value) { throw new UnsupportedOperationException("Read-only memory"); }
            @Override public void write(int at, T[] values, int count) { throw new UnsupportedOperationException("Read-only memory"); }
            @Override public void clear() { throw new UnsupportedOperationException("Read-only memory"); }
        };
    }

    /** Reads the single argument of an expression function as a non-negative location. */
    public static int location(List<Object> args) {
        if (args.size() != 1 || !(args.get(0) instanceof Number))
            throw new IllegalArgumentException("Expected one numeric location");
        long value = ((Number) args.get(0)).longValue();
        if (value < 0 || value > Integer.MAX_VALUE) throw new IllegalArgumentException("Location outside machine");
        return (int) value;
    }

    private Supplier<Object> binding(String name) {
        Supplier<Object> binding = recorder.binding(name);
        if (binding == null) throw new IllegalArgumentException("Unknown " + machine + " value: " + name);
        return binding;
    }

    private Function<List<Object>, Object> function(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        Function<List<Object>, Object> function = functions.get(key);
        if (function != null) return function;
        if (key.equals("reg")) return args -> {
            if (args.size() != 1) throw new IllegalArgumentException("reg expects one value");
            Object value = args.get(0);
            return value instanceof String ? binding((String) value).get() : value;
        };
        if (tapes.isEmpty() && (key.equals("read") || key.equals("write"))) {
            boolean write = key.equals("write");
            return args -> recorder.accessed(location(args), write);
        }
        function = memory == null ? null : ExpressionParser.memoryFunction(key, machine, memory, DebuggingSupport::location);
        if (function == null) throw new IllegalArgumentException("Unknown " + machine + " function: " + name);
        return function;
    }

    private void decode() {
        if (decoder == null) return;
        try {
            instruction = decoder.decode(address);
        } catch (InvalidInstructionException | RuntimeException failure) {
            instruction = null;
        }
    }

    private StepView capture() {
        String text = summary, bytes = encoding;
        if (text == null) {
            text = instruction == null ? INVALID : instruction.mnemonic();
            bytes = instruction == null ? UNAVAILABLE : instruction.encoding();
        }
        return recorder.after(address, located, text, bytes);
    }

    /**
     * Hands observers between threads. Attach and detach from any thread; step and block callbacks run on the
     * CPU execution thread.
     */
    @NotThreadSafe
    static final class Handoff {
        private final Runnable beforeInstruction;
        private final Runnable beforeCapture;
        private final Supplier<StepView> afterCapture;
        private final Consumer<Boolean> activityChanged;
        private final AtomicReference<Registration> registration = new AtomicReference<>();
        private final AtomicInteger activityRequests = new AtomicInteger();
        // Confined to the execution thread; rich captures belong to one registration's complete step.
        private Registration step;
        private Debugging.Capture stepCapture;
        private boolean instructionCaptured, fullCapturePrepared, batchInstructions;

        private static final class Registration {
            final Debugging.Observer observer;
            final CompletableFuture<Void> ready = new CompletableFuture<>();
            volatile Debugging.Capture capture;

            Registration(Debugging.Observer observer, Debugging.Capture capture) {
                this.observer = observer;
                this.capture = capture;
            }
        }

        Handoff(Runnable beforeInstruction, Runnable beforeCapture,
                Supplier<StepView> afterCapture, Consumer<Boolean> activityChanged) {
            this.beforeInstruction = Objects.requireNonNull(beforeInstruction);
            this.beforeCapture = Objects.requireNonNull(beforeCapture);
            this.afterCapture = Objects.requireNonNull(afterCapture);
            this.activityChanged = Objects.requireNonNull(activityChanged);
        }

        public boolean isActive() { return registration.get() != null; }
        public boolean isCapturing() {
            Registration current = registration.get();
            return current != null && current.capture == Debugging.Capture.FULL;
        }
        public boolean requiresAccesses() {
            Registration current = registration.get();
            return current != null && current.capture != Debugging.Capture.INSTRUCTION;
        }

        public AutoCloseable observe(Debugging.Observer next, Debugging.Capture capture) {
            Objects.requireNonNull(next);
            Objects.requireNonNull(capture);
            Registration installed = new Registration(next, capture);
            if (!registration.compareAndSet(null, installed))
                throw new IllegalStateException("Debugging observer already installed");
            activity();
            return () -> detach(installed);
        }

        /** Called for every semantic step, including the inactive fast path. */
        public boolean begin() {
            step = null;
            instructionCaptured = false;
            fullCapturePrepared = false;
            batchInstructions = false;
            Registration current = readyRegistration(null);
            if (current == null) return true;
            try {
                if (current.observer.beforeStep()) return false;
            } catch (RuntimeException failure) {
                failed(current, "Before-step observer failed", failure);
                detach(current);
                return true;
            }
            // A capture-mode update inside beforeStep still belongs to this observer's next instruction.
            current = readyRegistration(current.observer);
            if (current == null) return true;
            step = current;
            stepCapture = current.capture;
            try {
                beforeInstruction.run();
                instructionCaptured = true;
            } catch (RuntimeException failure) {
                failed(current, "Instruction capture failed", failure);
            }
            if (stepCapture == Debugging.Capture.FULL && registration.get() == current) {
                try { beforeCapture.run(); fullCapturePrepared = true; }
                catch (RuntimeException failure) { captureFailed(current, failure); }
            }
            return true;
        }

        public boolean end(boolean completed, Optional<DecodedInstruction> instruction, OptionalInt nextAddress) {
            Registration current = step;
            step = null;
            batchInstructions = false;
            if (!sameObserver(current, registration.get())) return false;
            Optional<StepView> view = Optional.empty();
            if (stepCapture == Debugging.Capture.FULL && fullCapturePrepared && registration.get() == current) {
                try { view = Optional.of(Objects.requireNonNull(afterCapture.get())); }
                catch (RuntimeException failure) { captureFailed(current, failure); }
            }
            Registration latest = registration.get();
            if (!sameObserver(current, latest)) return false;
            if (latest != current) view = Optional.empty();
            try {
                return current.observer.afterStep(new Debugging.Step(
                        completed, instructionCaptured ? instruction : Optional.empty(), nextAddress, view));
            } catch (RuntimeException failure) {
                failed(current, "After-step observer failed", failure);
                detach(current);
                return false;
            }
        }

        /** Queries opt-in after begin and before guest effects; a successful result authorizes this step's block. */
        public boolean canBatchInstructions() {
            batchInstructions = false;
            Registration current = step;
            Registration latest = registration.get();
            if (!instructionCaptured || stepCapture != Debugging.Capture.INSTRUCTION
                    || !sameObserver(current, latest) || latest.capture != Debugging.Capture.INSTRUCTION) return false;
            try {
                boolean supported = current.observer.canBatchInstructions();
                latest = registration.get();
                batchInstructions = supported && step == current && sameObserver(current, latest)
                        && latest.capture == Debugging.Capture.INSTRUCTION;
            } catch (RuntimeException failure) {
                failed(current, "Instruction batching query failed", failure);
            }
            return batchInstructions;
        }

        /** Completes a block previously authorized by canBatchInstructions; mode changes cannot erase executed facts. */
        public void endBlock(Debugging.Block block) {
            Registration current = step;
            step = null;
            boolean authorized = batchInstructions;
            batchInstructions = false;
            if (!sameObserver(current, registration.get())) return;
            if (!authorized) {
                failed(current, "Instruction block was not authorized", new IllegalStateException("Batching requires observer opt-in"));
                return;
            }
            try {
                current.observer.afterBlock(Objects.requireNonNull(block));
            } catch (RuntimeException failure) {
                failed(current, "After-block observer failed", failure);
                detach(current);
            }
        }

        private Registration readyRegistration(Debugging.Observer expected) {
            Registration current;
            do {
                current = registration.get();
                if (current == null || expected != null && current.observer != expected) return null;
                // Activity callbacks run without locks; wait before entering any observer callback.
                current.ready.join();
            } while (registration.get() != current);
            return current;
        }

        private static boolean sameObserver(Registration first, Registration second) {
            return first != null && second != null && first.observer == second.observer;
        }

        private void captureFailed(Registration current, RuntimeException failure) {
            // Preserve instruction observation and access watches after presentation capture fails.
            current.capture = Debugging.Capture.ACCESSES;
            stepCapture = Debugging.Capture.ACCESSES;
            failed(current, "Step capture failed", failure);
        }

        private void detach(Registration current) {
            if (!registration.compareAndSet(current, null)) return;
            current.ready.complete(null);
            activity();
        }

        private void activity() {
            // Drain reentrant/concurrent updates without holding a lock across plugin/observer callbacks.
            if (activityRequests.getAndIncrement() != 0) return;
            int pending = 1;
            do {
                Registration current = registration.get();
                try { activityChanged.accept(current != null && current.capture != Debugging.Capture.INSTRUCTION); }
                catch (RuntimeException failure) { failed(current, "Debugging instrumentation failed", failure); }
                finally { if (current != null) current.ready.complete(null); }
                pending = activityRequests.addAndGet(-pending);
            } while (pending != 0);
        }

        private void failed(Registration current, String description, RuntimeException failure) {
            String message = description + ": " + failure.getMessage();
            LOGGER.log(Level.WARNING, message, failure);
            if (current != null && registration.get() == current) {
                try { current.observer.failed(message); }
                catch (RuntimeException reportingFailure) {
                    LOGGER.log(Level.WARNING, "Debugging failure reporting failed", reportingFailure);
                }
            }
        }
    }
}
