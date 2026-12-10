/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.plugin.Context;

import java.util.function.BiConsumer;

/**
 * Publishes successful builds of one payload type from a connected compiler.
 *
 * @param <C> payload type
 */
public interface CompilerContext<C> extends Context {
    /** The payload type this context was registered to provide. */
    Class<C> getPayloadClass();

    /**
     * Observes future publications. The second argument indicates whether a compatible load listener accepted the build.
     *
     * @param listener receives the program and load availability
     * @return operation that removes the publication listener
     */
    Runnable addPublicationListener(BiConsumer<CompiledProgram<C>, Boolean> listener);

    /** Registers a listener that can load future successful builds. */
    void addCompiledProgramListener(CompiledProgramListener<C> listener);

    void removeCompiledProgramListener(CompiledProgramListener<C> listener);

    /**
     * Loads this published snapshot through its compatible subscriber. A caller that has
     * already requested a load can still supply that snapshot after another build starts.
     */
    void loadProgram(CompiledProgram<?> program);

    /** Determines whether a published program can be loaded and loads it on request. */
    interface CompiledProgramListener<C> {
        default boolean canLoadProgram(CompiledProgram<C> program) {
            return false;
        }

        default void loadProgram(CompiledProgram<C> program) {
            throw new UnsupportedOperationException("The listener cannot load compiled programs");
        }
    }
}
