/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Thread-safe listener registration and publication for compiler contexts. */
public abstract class AbstractCompilerContext<C> implements CompilerContext<C> {
    private static final Logger LOGGER = LoggerFactory.getLogger(AbstractCompilerContext.class);
    private final Class<C> payloadClass;
    private final Set<CompiledProgramListener<C>> listeners = new CopyOnWriteArraySet<>();
    private final Set<BiConsumer<CompiledProgram<C>, Boolean>> publicationListeners = new CopyOnWriteArraySet<>();

    protected AbstractCompilerContext(Class<C> payloadClass) {
        this.payloadClass = Objects.requireNonNull(payloadClass);
    }

    @Override
    public final Class<C> getPayloadClass() {
        return payloadClass;
    }

    @Override
    public final Runnable addPublicationListener(BiConsumer<CompiledProgram<C>, Boolean> listener) {
        publicationListeners.add(Objects.requireNonNull(listener));
        return () -> publicationListeners.remove(listener);
    }

    @Override
    public final void addCompiledProgramListener(CompiledProgramListener<C> listener) {
        listeners.add(Objects.requireNonNull(listener));
    }

    @Override
    public final void removeCompiledProgramListener(CompiledProgramListener<C> listener) {
        listeners.remove(listener);
    }

    protected final synchronized void publish(CompiledProgram<C> program, Consumer<CompiledProgramListener<C>> onLoadTarget) {
        Objects.requireNonNull(program);
        boolean loadable = false;
        for (CompiledProgramListener<C> listener : listeners) {
            try {
                if (listener.canLoadProgram(program)) {
                    onLoadTarget.accept(listener);
                    loadable = true;
                    break;
                }
            } catch (VirtualMachineError | ThreadDeath fatal) {
                throw fatal;
            } catch (Throwable failure) {
                LOGGER.warn("Compiled program listener failed", failure);
            }
        }
        for (BiConsumer<CompiledProgram<C>, Boolean> listener : publicationListeners) {
            try {
                listener.accept(program, loadable);
            } catch (VirtualMachineError | ThreadDeath fatal) {
                throw fatal;
            } catch (Throwable failure) {
                LOGGER.warn("Compiler publication listener failed", failure);
            }
        }
    }
}
