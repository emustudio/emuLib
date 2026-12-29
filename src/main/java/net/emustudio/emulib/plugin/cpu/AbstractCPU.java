/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.cpu;

import net.emustudio.emulib.application.ApplicationApi;
import net.emustudio.emulib.application.PluginSettings;
import net.emustudio.emulib.application.annotations.Annotations;
import net.emustudio.emulib.emulation.CpuClock;
import net.emustudio.emulib.emulation.PassedCyclesListener;
import net.emustudio.emulib.plugin.AbstractPlugin;
import net.emustudio.emulib.plugin.PluginSetting;
import net.emustudio.emulib.plugin.memory.MemoryContext;
import net.emustudio.emulib.plugin.memory.MemoryListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Base class of a CPU plugin. It implements running, pausing, breakpoints and speed. A CPU implements instructions, in
 * {@link #stepInternal()}.
 * <p>
 * The context of the CPU should extend {@link AbstractCPUContext}.
 *
 * <h2>Speed</h2>
 * A CPU has an adjustable speed if its plugin descriptor declares this setting:
 * <pre>{@code
 * settings:
 *   - name: frequency_khz
 *     label: CPU frequency (kHz)
 *     type: float
 *     default: 2000
 * }</pre>
 * It must then call {@link #addCycles(long)} after every instruction, or after a batch of them, which keeps the speed.
 *
 * <h2>Recording</h2>
 * emuStudio can record executed instructions. Then the CPU executes them only with {@link #stepInternal()}. A CPU has to do
 * this in that method:
 * <ul>
 *   <li>write to memory through the context of the memory, not directly to its array,</li>
 *   <li>read data through a context returned by {@link #observeReads(MemoryContext)}, but fetch the instruction itself
 *       from the original context,</li>
 *   <li>call {@link #reportInput(String, int, Object)} and {@link #reportOutput(String, int, Object)} when an instruction
 *       reads a device or writes to it,</li>
 *   <li>call {@link #reportInterrupt(String)} when it accepts an interrupt.</li>
 * </ul>
 */
public abstract class AbstractCPU extends AbstractPlugin implements CPU {
    /**
     * Name of the setting with the speed of the CPU.
     */
    public static final String FREQUENCY_SETTING = "frequency_khz";

    private static final Logger LOGGER = LoggerFactory.getLogger(AbstractCPU.class);

    private final Annotations annotations;
    private final PluginSetting frequencySetting;       // null if the speed is not adjustable
    private final CpuClock clock;
    private final List<CPUListener> listeners = new CopyOnWriteArrayList<>();

    // Guards the beginning and the end of execution. It is never held during execution, so pause() and stop() do not wait.
    private final Object stateLock = new Object();
    private boolean executing;
    private volatile RunState runState = RunState.STATE_STOPPED_NORMAL;
    private volatile RunState requestedState;

    // Guards the order of notifications, so that the last one has the last state
    private final Object notificationLock = new Object();
    private RunState notifiedState = runState;
    private boolean internalStateChanged;
    private boolean notifying;

    private final AtomicReference<StepObserver> observer = new AtomicReference<>();
    // Only the emulation thread uses these two. The observer is set only during an observed step.
    private StepObserver activeObserver;
    private long stepCycles;

    /**
     * Creates the CPU.
     *
     * @param pluginId       ID of the plugin
     * @param applicationApi services of emuStudio
     * @param settings       settings of the plugin
     */
    protected AbstractCPU(long pluginId, ApplicationApi applicationApi, PluginSettings settings) {
        super(pluginId, applicationApi, settings);
        this.annotations = Objects.requireNonNull(applicationApi.getAnnotations());

        this.frequencySetting = getDescriptor().getSetting(FREQUENCY_SETTING).orElse(null);
        this.clock = createClock();
    }

    private CpuClock createClock() {
        if (frequencySetting == null) {
            return CpuClock.unlimited();
        }
        return settings.getDouble(FREQUENCY_SETTING).filter(AbstractCPU::isValidFrequency)
                .or(() -> frequencySetting.getDefault().map(Double.class::cast).filter(AbstractCPU::isValidFrequency))
                .map(CpuClock::new)
                .orElseGet(CpuClock::unlimited);
    }

    private static boolean isValidFrequency(double kHz) {
        if (kHz > 0) {
            return true;
        }
        LOGGER.warn("Setting {} is ignored, because it is not positive: {}", FREQUENCY_SETTING, kHz);
        return false;
    }

    /**
     * Executes one instruction, or accepts one interrupt, but never both. It runs on the emulation thread.
     * <p>
     * If it throws {@link IndexOutOfBoundsException}, directly or as the cause of another exception, the CPU stops with
     * {@link RunState#STATE_STOPPED_ADDR_FALLOUT}. Any other exception stops it with
     * {@link RunState#STATE_STOPPED_BAD_INSTR}.
     *
     * @return {@link RunState#STATE_RUNNING} if the CPU can go on, otherwise the reason why it stopped; for example,
     * {@link RunState#STATE_STOPPED_NORMAL} after an instruction which halts the CPU
     * @throws Exception if the instruction failed
     */
    protected abstract RunState stepInternal() throws Exception;

    /**
     * Executes instructions one by one. A CPU can override it to run faster. It must execute at least one instruction, and
     * ask {@link #canContinue(int)} before each of the others:
     * <pre>{@code
     * RunState state;
     * do {
     *     state = ...            // execute the instruction at pc, update pc
     *     addCycles(cycles);
     * } while (state == RunState.STATE_RUNNING && canContinue(pc));
     * return state;
     * }</pre>
     * The end of this method is not always the end of the run; it can be called again at once. It is not called while
     * emuStudio records instructions.
     *
     * @return {@link RunState#STATE_RUNNING} if the CPU can go on, otherwise the reason why it stopped
     * @throws Exception if an instruction failed, see {@link #stepInternal()}
     */
    protected RunState runInternal() throws Exception {
        RunState state;
        do {
            state = stepInternal();
        } while (state == RunState.STATE_RUNNING && canContinue(getInstructionLocation()));
        return state;
    }

    /**
     * Resets registers and other state of the CPU. The CPU is not running.
     *
     * @param address address of the first instruction
     */
    protected abstract void resetInternal(int address);

    /**
     * Returns the address of the next instruction. Any thread can call it.
     *
     * @return address
     */
    protected abstract int getInstructionLocation();

    /**
     * Sets the address of the next instruction. The CPU is not running.
     *
     * @param address address, which is always in the address space
     */
    protected abstract void setInstructionLocationInternal(int address);

    /**
     * Tells whether {@link #runInternal()} can execute the next instruction. It is fast enough to be called before every
     * instruction.
     *
     * @param address address of the next instruction
     * @return false if the CPU was paused or stopped, if there is a breakpoint at the address, or if instructions have to be
     * executed with {@link #stepInternal()} from now on
     */
    protected final boolean canContinue(int address) {
        return observer.get() == null && canRun(address);
    }

    private boolean canRun(int address) {
        return !isCancelled() && !annotations.contains(address, Annotations.Kind.BREAKPOINT);
    }

    private boolean isCancelled() {
        return requestedState != null || Thread.currentThread().isInterrupted();
    }

    /**
     * Adds cycles of executed instructions. It calls listeners of cycles, and it waits if the CPU is too fast. Only the
     * emulation thread can call it.
     *
     * @param cycles number of cycles since the last call
     */
    protected final void addCycles(long cycles) {
        stepCycles += cycles;
        clock.addCycles(cycles);
    }

    /**
     * Returns a memory which reports what instructions read. It is the same memory, so a CPU can use both. The CPU should
     * read data from this one, and fetch instructions from the original one. Only the emulation thread can read from it.
     *
     * @param memory memory
     * @param <C>    type of a cell
     * @return memory which reports reads if emuStudio records instructions
     */
    protected final <C> MemoryContext<C> observeReads(MemoryContext<C> memory) {
        return new ObservedMemory<>(memory);
    }

    /**
     * Reports that the current instruction read a value from a device. Nothing happens if emuStudio does not record
     * instructions. Only {@link #stepInternal()} should call it.
     *
     * @param source  what was read, for example {@code port}
     * @param address where the value was read, for example a port number
     * @param value   value
     */
    protected final void reportInput(String source, int address, Object value) {
        if (activeObserver != null) {
            notifyObserver(stepObserver -> stepObserver.input(source, address, value));
        }
    }

    /**
     * Reports that the current instruction wrote a value to a device. Nothing happens if emuStudio does not record
     * instructions. Only {@link #stepInternal()} should call it.
     *
     * @param source  what was written, for example {@code port}
     * @param address where the value was written, for example a port number
     * @param value   value
     */
    protected final void reportOutput(String source, int address, Object value) {
        if (activeObserver != null) {
            notifyObserver(stepObserver -> stepObserver.output(source, address, value));
        }
    }

    /**
     * Reports that the CPU accepted an interrupt. Nothing happens if emuStudio does not record instructions. Only
     * {@link #stepInternal()} should call it.
     *
     * @param description description for users, for example {@code RST 7}
     */
    protected final void reportInterrupt(String description) {
        if (activeObserver != null) {
            notifyObserver(stepObserver -> stepObserver.interrupt(description));
        }
    }

    /**
     * Changes the state of the CPU, for example a register, while the CPU is not running. The CPU cannot start until the
     * change is finished. Then it calls {@link CPUListener#internalStateChanged()}.
     * <p>
     * The change waits until listeners of the previous change return, so that they do not read a partly changed state.
     * Reading of the state does not need it.
     *
     * @param change change of the state
     * @param <T>    type of the result
     * @return what the change returned
     * @throws IllegalStateException if the CPU is running
     */
    protected final <T> T whileStopped(Supplier<T> change) {
        T result;
        synchronized (notificationLock) {
            synchronized (stateLock) {
                if (executing) {
                    throw new IllegalStateException("The CPU is running");
                }
                result = change.get();
            }
            notifyListeners(true);
        }
        return result;
    }

    /**
     * {@inheritDoc}
     * <p>
     * If the calling thread is interrupted, the CPU is paused, and the thread stays interrupted.
     */
    @Override
    public final RunState run() {
        // Waits until listeners of the previous change return, so that they do not see the CPU running
        synchronized (notificationLock) {
            if (!begin(RunState.STATE_RUNNING)) {
                return runState;
            }
        }
        RunState state = RunState.STATE_STOPPED_BAD_INSTR;
        try {
            notifyListeners(false);
            // A breakpoint of the first instruction is ignored, but a listener could have paused or stopped the CPU
            boolean canRun = !isCancelled();
            state = RunState.STATE_RUNNING;
            while (canRun) {
                state = RunState.STATE_STOPPED_BAD_INSTR;       // if an error is thrown
                StepObserver stepObserver = observer.get();
                state = stepObserver == null ? runInternal() : stepObserved(stepObserver);
                canRun = state == RunState.STATE_RUNNING && canRun(getInstructionLocation());
            }
        } catch (Exception e) {
            state = toRunState(e);
        } finally {
            state = end(state);
        }
        return state;
    }

    @Override
    public final RunState step() {
        // The visible state does not change, so listeners are not called twice for every instruction. They still have to
        // return from the previous change, because they could be reading the state of the stopped CPU.
        synchronized (notificationLock) {
            if (!begin(RunState.STATE_STOPPED_BREAK)) {
                return runState;
            }
        }
        RunState state = RunState.STATE_STOPPED_BAD_INSTR;
        try {
            StepObserver stepObserver = observer.get();
            state = stepObserver == null ? stepInternal() : stepObserved(stepObserver);
        } catch (Exception e) {
            state = toRunState(e);
        } finally {
            state = end(state);
        }
        return state;
    }

    @Override
    public final void pause() {
        synchronized (stateLock) {
            if (executing && requestedState == null) {
                requestedState = RunState.STATE_STOPPED_BREAK;
                clock.stop();
            }
        }
    }

    @Override
    public final void stop() {
        synchronized (stateLock) {
            if (executing) {
                requestedState = RunState.STATE_STOPPED_NORMAL;
                clock.stop();
                return;
            }
            if (runState == RunState.STATE_STOPPED_BREAK) {
                runState = RunState.STATE_STOPPED_NORMAL;
            }
        }
        notifyListeners(false);
    }

    /**
     * Resets the CPU to the address 0.
     */
    @Override
    public void reset() {
        reset(0);
    }

    @Override
    public final void reset(int address) {
        whileStopped(() -> {
            resetInternal(address);
            runState = RunState.STATE_STOPPED_BREAK;
            return null;
        });
    }

    @Override
    public final void setInstructionLocation(int address) {
        if (address < 0 || address >= getAddressSpaceSize()) {
            throw new IllegalArgumentException("Address " + address + " is out of the address space of the CPU");
        }
        whileStopped(() -> {
            setInstructionLocationInternal(address);
            return null;
        });
    }

    /**
     * {@inheritDoc}
     *
     * @return true, because this class implements breakpoints
     */
    @Override
    public boolean isBreakpointSupported() {
        return true;
    }

    /**
     * {@inheritDoc}
     * <p>
     * The frequency is saved in the setting {@value #FREQUENCY_SETTING}, but not in automation. If the setting has choices,
     * the frequency must be one of them.
     */
    @Override
    public final void setTargetFrequencyKHz(double kHz) {
        checkFrequency(kHz);
        if (!applicationApi.getRunMode().isAutomation()) {
            settings.set(FREQUENCY_SETTING, kHz);
        }
        clock.setTargetFrequencyKHz(kHz);
    }

    final void setUnsavedFrequencyKHz(double kHz) {
        checkFrequency(kHz);
        clock.setTargetFrequencyKHz(kHz);
    }

    private void checkFrequency(double kHz) {
        if (frequencySetting == null) {
            throw new UnsupportedOperationException("The CPU does not have an adjustable frequency");
        }
        if (!(kHz > 0)) {
            throw new IllegalArgumentException("CPU frequency must be positive, but is " + kHz + " kHz");
        }
        frequencySetting.convert(kHz);
    }

    @Override
    public final void setStepObserver(StepObserver observer) {
        this.observer.set(observer);
    }

    final RunState getRunState() {
        return runState;
    }

    final boolean isFrequencySupported() {
        return frequencySetting != null;
    }

    final double getTargetFrequencyKHz() {
        return isFrequencySupported() ? clock.getTargetFrequencyKHz() : Double.NaN;
    }

    final double getMeasuredFrequencyKHz() {
        return clock.getMeasuredFrequencyKHz();
    }

    final void addCPUListener(CPUListener listener) {
        listeners.add(Objects.requireNonNull(listener));
    }

    final void removeCPUListener(CPUListener listener) {
        listeners.remove(listener);
    }

    final void addPassedCyclesListener(PassedCyclesListener listener) {
        clock.addPassedCyclesListener(listener);
    }

    final void removePassedCyclesListener(PassedCyclesListener listener) {
        clock.removePassedCyclesListener(listener);
    }

    private boolean begin(RunState state) {
        synchronized (stateLock) {
            if (executing || runState != RunState.STATE_STOPPED_BREAK) {
                return false;
            }
            executing = true;
            requestedState = null;
            runState = state;
            if (state == RunState.STATE_RUNNING) {
                clock.start();
            }
            return true;
        }
    }

    private RunState end(RunState state) {
        RunState finalState = state;
        synchronized (stateLock) {
            clock.stop();
            if (state == RunState.STATE_RUNNING || state == RunState.STATE_STOPPED_BREAK) {
                finalState = requestedState == null ? RunState.STATE_STOPPED_BREAK : requestedState;
            }
            runState = finalState;
            executing = false;
        }
        notifyListeners(true);
        return finalState;
    }

    private RunState stepObserved(StepObserver stepObserver) {
        int address = getInstructionLocation();
        activeObserver = stepObserver;
        stepCycles = 0;
        notifyObserver(active -> active.beforeStep(address));

        RunState state = RunState.STATE_STOPPED_BAD_INSTR;
        try {
            state = stepInternal();
        } catch (Exception e) {
            state = toRunState(e);
        } finally {
            RunState finalState = state;
            notifyObserver(active -> active.afterStep(getInstructionLocation(), stepCycles, finalState));
            activeObserver = null;
        }
        return state;
    }

    private void notifyObserver(Consumer<StepObserver> notification) {
        StepObserver stepObserver = activeObserver;
        if (stepObserver == null) {
            return;
        }
        try {
            notification.accept(stepObserver);
        } catch (Throwable e) {
            activeObserver = null;
            observer.compareAndSet(stepObserver, null);
            LOGGER.error("Observer of instructions failed; it will not be called again", e);
        }
    }

    private RunState toRunState(Exception e) {
        if (e instanceof InterruptedException) {
            Thread.currentThread().interrupt();
            return RunState.STATE_STOPPED_BREAK;
        }
        LOGGER.error("Instruction failed; next address is {}", getInstructionLocation(), e);
        return e instanceof IndexOutOfBoundsException || e.getCause() instanceof IndexOutOfBoundsException
                ? RunState.STATE_STOPPED_ADDR_FALLOUT
                : RunState.STATE_STOPPED_BAD_INSTR;
    }

    private void notifyListeners(boolean internalStateChanged) {
        if (Thread.holdsLock(stateLock)) {
            return;     // It is a part of a bigger change, which calls the listeners when it is finished
        }
        synchronized (notificationLock) {
            this.internalStateChanged |= internalStateChanged;
            if (notifying) {
                return;     // A listener changed the state; the loop below continues when the listener returns
            }
            notifying = true;
            try {
                boolean changed;
                do {
                    changed = notifyNextChange();
                } while (changed);
            } finally {
                notifying = false;
            }
        }
    }

    private boolean notifyNextChange() {
        RunState state = runState;
        if (state != notifiedState) {
            notifiedState = state;
            notifyListeners(listener -> listener.runStateChanged(state));
            return true;
        }
        if (!internalStateChanged || state == RunState.STATE_RUNNING) {
            return false;       // The end of the run announces the internal state
        }
        internalStateChanged = false;
        notifyListeners(CPUListener::internalStateChanged);
        return true;
    }

    private void notifyListeners(Consumer<CPUListener> notification) {
        for (CPUListener listener : listeners) {
            try {
                notification.accept(listener);
            } catch (Throwable e) { // other listeners must learn about the change
                LOGGER.error("CPU listener failed", e);
            }
        }
    }

    private final class ObservedMemory<C> implements MemoryContext<C> {
        private final MemoryContext<C> memory;

        private ObservedMemory(MemoryContext<C> memory) {
            this.memory = Objects.requireNonNull(memory);
        }

        @Override
        public C read(int address) {
            C value = memory.read(address);
            if (activeObserver != null) {
                notifyObserver(stepObserver -> stepObserver.read(address, value));
            }
            return value;
        }

        @Override
        public C[] read(int address, int count) {
            C[] values = memory.read(address, count);
            if (activeObserver != null) {
                notifyObserver(stepObserver -> {
                    for (int i = 0; i < values.length; i++) {
                        stepObserver.read(address + i, values[i]);
                    }
                });
            }
            return values;
        }

        @Override
        public void write(int address, C value) {
            memory.write(address, value);
        }

        @Override
        public void write(int address, C[] values) {
            memory.write(address, values);
        }

        @Override
        public C peek(int address) {
            return memory.peek(address);
        }

        @Override
        public Class<C> getCellType() {
            return memory.getCellType();
        }

        @Override
        public void addMemoryListener(MemoryListener listener) {
            memory.addMemoryListener(listener);
        }

        @Override
        public void removeMemoryListener(MemoryListener listener) {
            memory.removeMemoryListener(listener);
        }
    }
}
