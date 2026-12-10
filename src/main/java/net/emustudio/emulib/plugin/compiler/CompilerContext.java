/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.plugin.Context;

import java.util.List;
import java.util.Optional;

/** Provides the most recent successful build from a connected compiler. */
public interface CompilerContext extends Context {
    /** Empty until a build succeeds and while a new build is running or has failed. */
    Optional<CompiledProgram> getLatestProgram();

    /** Adds a listener for future successful builds. Resolving this context requires a plugin connection. */
    void addBuildListener(BuildListener listener);

    void removeBuildListener(BuildListener listener);

    /** Offers collected for this exact program if it is still the latest build. */
    List<LoadAction> getLoadActions(CompiledProgram program);

    /** Receives a successful build and may offer a deferred load action for it. */
    @FunctionalInterface
    interface BuildListener extends Context {
        Optional<LoadAction> onBuild(CompiledProgram program);

        @Override
        default String getName() {
            return "Compiler build listener";
        }
    }

    /** Places the program that was offered to its listener. The caller chooses when to load. */
    @FunctionalInterface
    interface LoadAction extends Context {
        void load();

        @Override
        default String getName() {
            return "Load compiled program";
        }
    }
}
