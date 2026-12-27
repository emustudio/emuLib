/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.plugin.Context;

import java.util.Map;
import java.util.Optional;

/**
 * What other plugins see of the compiler. They cannot start a compilation, only the user can.
 * <p>
 * Any thread can call all methods.
 *
 * @param <P> type of the payload of a compiled program, for example {@link ByteCode}
 * @see DefaultCompilerContext
 */
public interface CompilerContext<P> extends Context {

    /**
     * Returns the last compiled program.
     *
     * @return program, or empty if nothing was compiled yet, or if the last compilation failed
     */
    Optional<CompiledProgram<P>> getCompiledProgram();

    /**
     * Offers the user to load compiled programs into the calling plugin. After a successful compilation, emuStudio shows the
     * button "Load to" with the label.
     * <p>
     * Plugins should call it in {@link net.emustudio.emulib.plugin.Plugin#initialize()}.
     *
     * @param label  name of the target, for example "memory"
     * @param loader loader. If it is already added, only its label changes.
     * @throws IllegalArgumentException if the label is blank
     */
    void addProgramLoader(String label, ProgramLoader<P> loader);

    /**
     * Removes a loader.
     *
     * @param loader loader; nothing happens if it is not added
     */
    void removeProgramLoader(ProgramLoader<P> loader);

    /**
     * Returns the added loaders. It is for emuStudio, which shows them to the user.
     *
     * @return immutable copy of loaders with their labels, in the order in which they were added
     */
    Map<ProgramLoader<P>, String> getProgramLoaders();
}
