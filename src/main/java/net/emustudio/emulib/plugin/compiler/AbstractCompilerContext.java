/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** Thread-safe listener registration and publication for compiler contexts. */
public abstract class AbstractCompilerContext<C> implements CompilerContext<C> {
    private final Class<C> payloadClass;
    private final Map<CompiledProgramListener<C>, String> listeners = new LinkedHashMap<>();
    private volatile CompiledProgram<C> publishedProgram;

    protected AbstractCompilerContext(Class<C> payloadClass) {
        this.payloadClass = Objects.requireNonNull(payloadClass);
    }

    @Override
    public final Class<C> getPayloadClass() {
        return payloadClass;
    }

    @Override
    public final Optional<CompiledProgram<C>> getPublishedProgram() {
        return Optional.ofNullable(publishedProgram);
    }

    @Override
    public final void clearPublishedProgram() {
        publishedProgram = null;
    }

    @Override
    public final synchronized void addCompiledProgramListener(String name, CompiledProgramListener<C> listener) {
        if (name.isBlank()) throw new IllegalArgumentException("Load target name must not be blank");
        listeners.put(Objects.requireNonNull(listener), name);
    }

    @Override
    public final synchronized void removeCompiledProgramListener(CompiledProgramListener<C> listener) {
        listeners.remove(listener);
    }

    @Override
    public final synchronized Map<CompiledProgramListener<C>, String> getCompiledProgramListeners() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(listeners));
    }

    protected final void publish(CompiledProgram<C> program) {
        publishedProgram = Objects.requireNonNull(program);
    }
}
