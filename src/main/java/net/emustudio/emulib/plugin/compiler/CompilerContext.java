/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.plugin.Context;

import java.util.Map;
import java.util.Optional;

/**
 * Publishes successful builds of one payload type from a connected compiler.
 *
 * @param <C> payload type
 */
public interface CompilerContext<C> extends Context {
    /** The payload type this context was registered to provide. */
    Class<C> getPayloadClass();

    /** Returns the program published since the host last cleared this context. */
    Optional<CompiledProgram<C>> getPublishedProgram();

    /** Clears the publication before the host starts a new build. */
    void clearPublishedProgram();

    /**
     * Registers a load target. The host can display the name after “Load to”.
     *
     * @param name non-blank target name
     * @param listener the load target
     */
    void addCompiledProgramListener(String name, CompiledProgramListener<C> listener);

    void removeCompiledProgramListener(CompiledProgramListener<C> listener);

    /** Returns a registration-order snapshot of the listeners and their target names. */
    Map<CompiledProgramListener<C>, String> getCompiledProgramListeners();

    /**
     * A target that the host can offer after compilation. Plugins register with a connected
     * compiler context during initialization and remove their listener when destroyed.
     *
     * @param <C> the compiler's payload type
     */
    interface CompiledProgramListener<C> extends Context {
        @Override
        default String getName() {
            return "Compiled program load target";
        }

        /** Whether the host should pause execution for the load and prepare the CPU and debugger afterward. */
        default boolean preparesExecution() {
            return false;
        }

        /** Called by the host after compilation. Implementations must not change emulator state. */
        default boolean canLoadProgram(CompiledProgram<C> program) {
            return false;
        }

        /**
         * Loads the supplied snapshot on request from the host. The request can outlive
         * the build that created it. Targets that do not prepare execution coordinate
         * their own side effects with the virtual computer.
         *
         * @param program the snapshot associated with the selected load action
         */
        default void loadProgram(CompiledProgram<C> program) {
            throw new UnsupportedOperationException("The listener cannot load compiled programs");
        }
    }
}
