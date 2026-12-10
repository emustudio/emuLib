/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

/** Thread-safe latest-build storage for compiler contexts. */
public abstract class AbstractCompilerContext<C> implements CompilerContext<C>, CompilerListener {
    private static final Logger LOGGER = LoggerFactory.getLogger(AbstractCompilerContext.class);
    private final Class<C> payloadClass;
    private final Set<CompiledProgramListener<C>> listeners = new CopyOnWriteArraySet<>();
    // CompiledProgram uses identity equality. Queued loads keep their snapshot alive.
    private final Map<CompiledProgram<C>, CompiledProgramListener<C>> loadTargets =
            Collections.synchronizedMap(new WeakHashMap<>());
    private volatile CompiledProgram<C> program;
    private volatile long publicationVersion;
    private volatile long loadableVersion = -1;

    protected AbstractCompilerContext(Class<C> payloadClass) {
        this.payloadClass = Objects.requireNonNull(payloadClass);
    }

    @Override
    public final Class<C> getPayloadClass() {
        return payloadClass;
    }

    @Override
    public final Optional<CompiledProgram<C>> getLatestProgram() {
        return Optional.ofNullable(program);
    }

    @Override
    public final void addCompiledProgramListener(CompiledProgramListener<C> listener) {
        listeners.add(Objects.requireNonNull(listener));
    }

    @Override
    public final void removeCompiledProgramListener(CompiledProgramListener<C> listener) {
        listeners.remove(listener);
    }

    @Override
    public final boolean canLoadProgram(CompiledProgram<?> requestedProgram) {
        long version = publicationVersion;
        // A concurrent publication can change the program between these reads.
        return requestedProgram != null && version == loadableVersion && program == requestedProgram
                && version == publicationVersion;
    }

    @Override
    public final void loadProgram(CompiledProgram<?> program) {
        CompiledProgramListener<C> target = loadTargets.get(program);
        if (target == null) throw new IllegalStateException("The compiler has no load target for this program");
        // Only a program published by this context can have an entry in loadTargets.
        @SuppressWarnings("unchecked")
        CompiledProgram<C> published = (CompiledProgram<C>) program;
        target.loadProgram(published);
    }

    protected final synchronized void clearProgram() {
        publicationVersion++;
        program = null;
    }

    @Override
    public final void onStart() {
        clearProgram();
    }

    @Override
    public final void onMessage(CompilerMessage message) {
    }

    /** Publishes a successful build produced by the compiler that owns this context. */
    public final synchronized void setProgram(CompiledProgram<C> program) {
        Objects.requireNonNull(program);
        long version = ++publicationVersion;
        this.program = program;
        for (CompiledProgramListener<C> listener : listeners) {
            try {
                if (listener.canLoadProgram(program)) {
                    if (publicationVersion == version) {
                        loadTargets.put(program, listener);
                        loadableVersion = version;
                    }
                    return;
                }
            } catch (VirtualMachineError | ThreadDeath fatal) {
                throw fatal;
            } catch (Throwable failure) {
                LOGGER.warn("Compiled program listener failed", failure);
            }
        }
    }

}
