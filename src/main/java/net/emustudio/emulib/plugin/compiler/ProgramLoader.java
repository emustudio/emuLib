/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import java.io.IOException;

/**
 * Takes a compiled program and uses it in its own way: a memory loads it, a disk saves it into its image, and a tape records
 * it. The user decides which loader is used.
 *
 * @param <P> type of the payload
 */
public interface ProgramLoader<P> {

    /**
     * Tells whether the plugin can take the program now. emuStudio asks after the compilation, and offers only the loaders
     * which return true. The method must not change anything.
     *
     * @param program compiled program
     * @return true if {@link #load} can be called
     */
    boolean canLoad(CompiledProgram<P> program);

    /**
     * Takes the program. It must not reset the computer. The program can overlap other programs loaded before.
     *
     * @param program compiled program
     * @throws IOException if the program could not be loaded. The message is shown to the user.
     */
    void load(CompiledProgram<P> program) throws IOException;
}
