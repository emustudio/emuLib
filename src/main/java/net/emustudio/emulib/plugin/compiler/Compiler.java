/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.plugin.Plugin;
import net.emustudio.emulib.io.FileType;

import javax.annotation.concurrent.Immutable;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Compiler plugin root interface.
 * <p>
 * Should be implemented by a plugin. There should exist just one implementation.
 * Compilers usually extend {@link AbstractCompiler}.
 */
public interface Compiler extends Plugin {

    /** Output formats that a compiler may let the caller select for one compilation. */
    enum OutputFormat {
        HEX("hex"), BIN("bin"), TAP("tap"), TZX("tzx"), PRL("rsx");

        private final String extension;

        OutputFormat(String extension) {
            this.extension = extension;
        }

        /** Returns the default extension, without a dot. */
        public String extension() {
            return extension;
        }

        /** Parses a format name without regard to case. */
        public static OutputFormat parse(String name) {
            return valueOf(name.toUpperCase(Locale.ROOT));
        }
    }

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
     * Usually a successfully compiled program is loaded in memory.
     *
     * @param inputPath  input file path (source code)
     * @param outputPath optional output file path
     */
    void compile(Path inputPath, Optional<Path> outputPath);

    /**
     * Compiles in the requested format for this call without changing compiler settings.
     * A supplied output path is used as given. If the compiler cannot produce the requested format,
     * it reports a compilation error or throws {@link UnsupportedOperationException}.
     *
     * @param inputPath source file
     * @param outputPath optional output file path
     * @param format requested output format
     */
    default void compile(Path inputPath, Optional<Path> outputPath, OutputFormat format) {
        throw new UnsupportedOperationException("Compiler does not support output format " + format);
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
     * Determine if automation is supported.
     *
     * @return true by default
     */
    @Override
    default boolean isAutomationSupported() {
        return true;
    }
}
