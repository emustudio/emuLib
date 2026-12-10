/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.application.ContextNotFoundException;
import net.emustudio.emulib.application.ContextPool;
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
public abstract class AbstractCompilerContext implements CompilerContext {
    private static final Logger LOGGER = LoggerFactory.getLogger(AbstractCompilerContext.class);
    private final Set<CompiledProgramListener> listeners = new CopyOnWriteArraySet<>();
    // CompiledProgram uses identity equality. Queued loads keep their snapshot alive.
    private final Map<CompiledProgram, CompiledProgramListener> loadTargets = Collections.synchronizedMap(new WeakHashMap<>());
    private volatile Publication publication;

    static AbstractCompilerContext find(ContextPool pool, long compilerId) {
        if (pool == null) return null;
        try {
            CompilerContext context = pool.get(compilerId, CompilerContext.class);
            return context instanceof AbstractCompilerContext ? (AbstractCompilerContext) context : null;
        } catch (ContextNotFoundException absent) {
            return null;
        }
    }

    @Override
    public final Optional<CompiledProgram> getLatestProgram() {
        Publication current = publication;
        return current == null ? Optional.empty() : Optional.of(current.program);
    }

    @Override
    public final void addCompiledProgramListener(CompiledProgramListener listener) {
        listeners.add(Objects.requireNonNull(listener));
    }

    @Override
    public final void removeCompiledProgramListener(CompiledProgramListener listener) {
        listeners.remove(listener);
    }

    @Override
    public final boolean canLoadProgram(CompiledProgram program) {
        Publication current = publication;
        return current != null && current.program == program && current.loadable;
    }

    @Override
    public final void loadProgram(CompiledProgram program) {
        CompiledProgramListener target = loadTargets.get(program);
        if (target == null) throw new IllegalStateException("The compiler has no load target for this program");
        target.loadProgram(program);
    }

    protected final synchronized void clearProgram() {
        publication = null;
    }

    protected final synchronized void setProgram(CompiledProgram program) {
        Publication current = new Publication(Objects.requireNonNull(program));
        publication = current;
        for (CompiledProgramListener listener : listeners) {
            try {
                if (listener.canLoadProgram(program)) {
                    if (publication == current) {
                        loadTargets.put(program, listener);
                        current.loadable = true;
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

    private static final class Publication {
        private final CompiledProgram program;
        private volatile boolean loadable;

        private Publication(CompiledProgram program) {
            this.program = program;
        }
    }
}
