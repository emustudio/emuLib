/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.plugin.Context;

import java.util.Optional;

/**
 * Provides the most recent successful build of one payload type from a connected compiler.
 *
 * @param <C> payload type
 */
public interface CompilerContext<C> extends Context {
    /** The payload type this context was registered to provide. */
    Class<C> getPayloadClass();

    /** Empty until a build succeeds and while a new build is running or has failed. */
    Optional<CompiledProgram<C>> getLatestProgram();

    /** Registers a listener that can load future successful builds. */
    void addCompiledProgramListener(CompiledProgramListener<C> listener);

    void removeCompiledProgramListener(CompiledProgramListener<C> listener);

    /** Whether the latest published program can be loaded. */
    boolean canLoadProgram(CompiledProgram<?> program);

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
