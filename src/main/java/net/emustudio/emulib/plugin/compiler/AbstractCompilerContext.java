/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

/** Thread-safe latest-build storage for compiler contexts. */
public abstract class AbstractCompilerContext implements CompilerContext {
    private static final Logger LOGGER = LoggerFactory.getLogger(AbstractCompilerContext.class);
    private final Set<BuildListener> listeners = new CopyOnWriteArraySet<>();
    private volatile Publication publication;

    @Override
    public final Optional<CompiledProgram> getLatestProgram() {
        Publication current = publication;
        return current == null ? Optional.empty() : Optional.of(current.program);
    }

    @Override
    public final void addBuildListener(BuildListener listener) {
        listeners.add(Objects.requireNonNull(listener));
    }

    @Override
    public final void removeBuildListener(BuildListener listener) {
        listeners.remove(listener);
    }

    @Override
    public final List<LoadAction> getLoadActions(CompiledProgram program) {
        Publication current = publication;
        return current != null && current.program == program ? current.actions : List.of();
    }

    protected final synchronized void clearProgram() {
        publication = null;
    }

    protected final synchronized void setProgram(CompiledProgram program) {
        publication = new Publication(Objects.requireNonNull(program), List.of());
        List<LoadAction> actions = new ArrayList<>();
        for (BuildListener listener : listeners) {
            try {
                listener.onBuild(program).ifPresent(actions::add);
            } catch (VirtualMachineError | ThreadDeath fatal) {
                throw fatal;
            } catch (Throwable failure) {
                LOGGER.warn("Compiler build listener failed", failure);
            }
        }
        publication = new Publication(program, List.copyOf(actions));
    }

    private static final class Publication {
        private final CompiledProgram program;
        private final List<LoadAction> actions;

        private Publication(CompiledProgram program, List<LoadAction> actions) {
            this.program = program;
            this.actions = actions;
        }
    }
}
