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
     * <p>
     * A relative path in an include directive is searched first in the folder of the file with the directive, and then in
     * the search folders in their order. {@link IncludeResolver} finds the file.
     *
     * @param source        source file
     * @param output        output file. Its extension, which is one of {@link #getOutputFileTypes()}, selects the format.
     * @param searchFolders folders where included files are searched, in this order
     * @return true if the source code was compiled
     */
    boolean compile(Path source, Path output, List<Path> searchFolders);

    /**
     * Compiles a source file into an output file. Included files are searched only in the folder of the file with the
     * directive.
     *
     * @param source source file
     * @param output output file. Its extension, which is one of {@link #getOutputFileTypes()}, selects the format.
     * @return true if the source code was compiled
     * @see #compile(Path, Path, List)
     */
    default boolean compile(Path source, Path output) {
        return compile(source, output, List.of());
    }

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
