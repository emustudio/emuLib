/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.jcip.annotations.GuardedBy;
import net.jcip.annotations.ThreadSafe;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Compiler context for compilers which extend {@link AbstractCompiler}. A compiler publishes programs in it with
 * {@link AbstractCompiler#publish}.
 *
 * @param <P> type of the payload of a compiled program
 */
@ThreadSafe
public class DefaultCompilerContext<P> implements CompilerContext<P> {
    @GuardedBy("loaders")
    private final Map<ProgramLoader<P>, String> loaders = new LinkedHashMap<>();
    private volatile CompiledProgram<P> program;

    /**
     * Creates a context without a program.
     */
    public DefaultCompilerContext() {
    }

    @Override
    public final Optional<CompiledProgram<P>> getCompiledProgram() {
        return Optional.ofNullable(program);
    }

    @Override
    public final void addProgramLoader(String label, ProgramLoader<P> loader) {
        Objects.requireNonNull(loader);
        if (label.isBlank()) {
            throw new IllegalArgumentException("Label of a program loader must not be blank");
        }
        synchronized (loaders) {
            loaders.put(loader, label);
        }
    }

    @Override
    public final void removeProgramLoader(ProgramLoader<P> loader) {
        synchronized (loaders) {
            loaders.remove(loader);
        }
    }

    @Override
    public final Map<ProgramLoader<P>, String> getProgramLoaders() {
        synchronized (loaders) {
            return Collections.unmodifiableMap(new LinkedHashMap<>(loaders));
        }
    }

    final void setCompiledProgram(CompiledProgram<P> program) {
        this.program = program;
    }
}
