/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.cpu;

import net.emustudio.emulib.plugin.AbstractPlugin;
import net.emustudio.emulib.application.ApplicationApi;
import net.emustudio.emulib.application.settings.PluginSettings;

import java.util.Objects;
import java.util.concurrent.Callable;

/** Publishes CPU context state for synchronous operations scheduled by the host. */
public abstract class AbstractCPU extends AbstractPlugin implements CPU {
    private boolean destroyed;

    /**
     * Creates new instance of CPU.
     *
     * @param pluginID       plugin ID
     * @param applicationApi emuStudio API
     * @param settings       plugin custom settings
     */
    public AbstractCPU(long pluginID, ApplicationApi applicationApi, PluginSettings settings) {
        super(pluginID, applicationApi, settings);
    }

    @Override
    public final void reset() {
        reset(applicationApi.getProgramLocation());
    }

    @Override
    public final void reset(int location) {
        resetInternal(location);
        publishState(RunState.STATE_STOPPED_BREAK);
    }

    @Override
    public final boolean setInstructionLocation(int location) {
        boolean changed = setInstructionLocationInternal(location);
        if (changed) publishState(cpuContext().getRunState());
        return changed;
    }

    @Override
    public final RunState execute() throws Exception {
        return executeAndPublish(this::executeInternal);
    }

    @Override
    public final RunState step() throws Exception {
        return executeAndPublish(this::stepInternal);
    }

    private RunState executeAndPublish(Callable<RunState> operation) throws Exception {
        publishState(RunState.STATE_RUNNING);
        RunState result;
        try {
            result = Objects.requireNonNull(operation.call());
        } catch (Exception | Error failure) {
            publishState(classifyExecutionFailure(failure));
            throw failure;
        }
        publishState(result == RunState.STATE_RUNNING ? RunState.STATE_STOPPED_BREAK : result);
        return result;
    }

    /** Classifies a thrown execution failure, including an address error wrapped by a CPU engine. */
    public static RunState classifyExecutionFailure(Throwable failure) {
        return failure instanceof IndexOutOfBoundsException || failure.getCause() instanceof IndexOutOfBoundsException
                ? RunState.STATE_STOPPED_ADDR_FALLOUT : RunState.STATE_STOPPED_BAD_INSTR;
    }

    private void publishState(RunState state) {
        AbstractCPUContext context = cpuContext();
        context.fireStateChanged(state, context.getInstructionLocation(), context.getCpuFrequencyKhz());
    }

    /** Returns the same context instance the plugin registers for the host. */
    protected abstract AbstractCPUContext cpuContext();

    protected abstract RunState executeInternal() throws Exception;

    protected abstract RunState stepInternal() throws Exception;

    protected abstract void resetInternal(int location);

    protected abstract boolean setInstructionLocationInternal(int location);

    /** Host calls only after actual execution exit. No stop request or thread waiting occurs here. */
    @Override
    public final void destroy() {
        if (destroyed) return;
        destroyed = true;
        destroyInternal();
    }

    protected abstract void destroyInternal();
}
