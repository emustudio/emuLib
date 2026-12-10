/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.plugin.Plugin;
import net.emustudio.emulib.io.FileType;

import javax.annotation.concurrent.Immutable;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Compiler plugin root interface.
 * <p>
 * Should be implemented by a plugin. There should exist just one implementation.
 * Compilers usually extend {@link AbstractCompiler}.
 */
public interface Compiler extends Plugin {

    /**
     * Adds compiler listener.
     *
     * @param listener compiler listener
     */
    void addCompilerListener(CompilerListener listener);

    /**
     * Removes compiler listener.
     *
     * @param listener compiler listener
     */
    void removeCompilerListener(CompilerListener listener);

    /**
     * Compile given input file.
     * <p>
     * If output path is not given, it is derived by replacing the source file extension of the input path.
     *
     * @param inputPath  input file path (source code)
     * @param outputPath optional output file path
     * @throws CompileException if compilation fails
     */
    void compile(Path inputPath, Optional<Path> outputPath);

    /**
     * Loads a program published by this compiler through the listener that accepted it.
     * A queued load can still use its snapshot after another build.
     *
     * @param program the published snapshot
     * @throws IllegalStateException if this compiler has no load target for the snapshot
     */
    void loadProgram(CompiledProgram<?> program);

    /** Resolves an output path using the preferred extension of the selected type. */
    default Path outputPath(Path inputPath, FileType type) {
        return FileType.replaceExtension(inputPath, getSourceFileTypes(), type.getExtensions().get(0));
    }

    /**
     * Creates a lexical analyzer.
     *
     * @return new lexer object
     */
    LexicalAnalyzer createLexer();

    /**
     * Finds include targets in the current editor text. Compilers resolve them against
     * the source file using the same rules as during compilation.
     */
    default List<IncludeReference> findIncludes(Path sourceFile, String text) {
        return List.of();
    }

    /** A resolved include and the half-open UTF-16 range of its filename in the editor text. */
    @Immutable
    final class IncludeReference {
        public final int startOffset;
        public final int endOffset;
        public final Path target;

        public IncludeReference(int startOffset, int endOffset, Path target) {
            if (startOffset < 0 || endOffset <= startOffset) {
                throw new IllegalArgumentException("Invalid include filename range");
            }
            this.startOffset = startOffset;
            this.endOffset = endOffset;
            this.target = Objects.requireNonNull(target);
        }
    }

    /**
     * Coordinate convention of this compiler's memory source-position annotations. Declaring a
     * known unit also declares one-based lines, zero-based columns, and tabs counting as one
     * column. UNKNOWN means the consumer cannot safely resolve positions to source offsets.
     * Lexical Token offsets remain UTF-16 independently of this convention.
     */
    default SourceCodePosition.ColumnUnit getSourcePositionColumnUnit() {
        return SourceCodePosition.ColumnUnit.UNKNOWN;
    }

    /**
     * Get source file types supported by the compiler.
     *
     * @return supported source file types
     */
    List<FileType> getSourceFileTypes();

    /**
     * Output file types in preferred order. The first type is the default, and the first
     * extension of each type is preferred when deriving an output filename.
     * @return the supported output file types
     */
    List<FileType> getOutputFileTypes();

    /**
     * Determine if automation is supported.
     *
     * @return true by default
     */
    @Override
    default boolean isAutomationSupported() {
        return true;
    }
}
