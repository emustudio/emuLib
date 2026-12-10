/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.plugin.Context;

import java.util.Optional;

/** Provides the most recent successful build from a connected compiler. */
public interface CompilerContext extends Context {
    /** Empty until a build succeeds and while a new build is running or has failed. */
    Optional<CompiledProgram> getLatestProgram();

    /** Adds a listener for future successful builds. Resolving this context requires a plugin connection. */
    void addBuildListener(BuildListener listener);

    void removeBuildListener(BuildListener listener);

    /** Whether the latest published program can be loaded. */
    boolean canLoadProgram(CompiledProgram program);

    /**
     * Loads this published snapshot through its compatible subscriber. A caller that has
     * already requested a load can still supply that snapshot after another build starts.
     */
    void loadProgram(CompiledProgram program);

    /** Receives successful builds and can optionally load them on request. */
    @FunctionalInterface
    interface BuildListener {
        void onBuild(CompiledProgram program);

        default boolean canLoadProgram(CompiledProgram program) {
            return false;
        }

        default void loadProgram(CompiledProgram program) {
            throw new UnsupportedOperationException("The listener cannot load compiled programs");
        }
    }
}
