/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.io.FileType;
import net.emustudio.emulib.plugin.Plugin;

import java.nio.file.Path;
import java.util.List;

/**
 * Main interface of a compiler plugin. It is used by emuStudio only; other plugins see the {@link CompilerContext}.
 * <p>
 * A compiler should extend {@link AbstractCompiler}.
 */
public interface Compiler extends Plugin {

    /**
     * Compiles a source file into an output file. The method returns when the compilation is finished.
     * <p>
     * Errors are reported to {@link CompilerListener listeners}. After a success, the compiler has replaced its annotations
     * and the program is in the {@link CompilerContext}. After a failure, the compiler has no annotations and the context
     * has no program. The memory is not changed in either case.
     *
     * @param source source file
     * @param output output file. Its extension, which is one of {@link #getOutputFileTypes()}, selects the format.
     * @return true if the source code was compiled
     */
    boolean compile(Path source, Path output);

    /**
     * Returns types of source files.
     *
     * @return at least one type
     */
    List<FileType> getSourceFileTypes();

    /**
     * Returns types of output files.
     *
     * @return at least one type. The first extension of the first one is the default.
     */
    List<FileType> getOutputFileTypes();

    /**
     * Creates a lexical analyzer for highlighting of source code.
     *
     * @return new analyzer
     */
    LexicalAnalyzer createLexer();

    /**
     * Adds a listener of compilations.
     *
     * @param listener listener
     */
    void addCompilerListener(CompilerListener listener);

    /**
     * Removes a listener of compilations.
     *
     * @param listener listener; nothing happens if it is not added
     */
    void removeCompilerListener(CompilerListener listener);
}
