/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.jcip.annotations.Immutable;

import java.nio.file.Path;
import java.util.Objects;

/**
 * Position in a source file.
 */
@Immutable
public final class SourceCodePosition {
    private final Path file;
    private final int line;
    private final int column;

    /**
     * Creates a position.
     *
     * @param file   source file
     * @param line   line, from 1
     * @param column column, from 0, which is the number of characters before the position. A tab is one character, and so is
     *               a character which Java stores in two {@code char}s. ANTLR counts lines and columns in the same way.
     * @throws IllegalArgumentException if the line or the column is too small
     */
    public SourceCodePosition(Path file, int line, int column) {
        if (line < 1 || column < 0) {
            throw new IllegalArgumentException("Invalid position in a source file: line " + line + ", column " + column);
        }
        this.file = Objects.requireNonNull(file);
        this.line = line;
        this.column = column;
    }

    /**
     * Returns the source file.
     *
     * @return file
     */
    public Path getFile() {
        return file;
    }

    /**
     * Returns the line.
     *
     * @return line, from 1
     */
    public int getLine() {
        return line;
    }

    /**
     * Returns the column.
     *
     * @return column, from 0
     */
    public int getColumn() {
        return column;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof SourceCodePosition)) return false;
        SourceCodePosition that = (SourceCodePosition) o;
        return line == that.line && column == that.column && file.equals(that.file);
    }

    @Override
    public int hashCode() {
        return Objects.hash(file, line, column);
    }

    /**
     * Returns the position for the user.
     *
     * @return for example {@code program.asm:3:1}, where both the line and the column are from 1, as in text editors
     */
    @Override
    public String toString() {
        Path name = file.getFileName();
        return (name == null ? file : name) + ":" + line + ":" + (column + 1);
    }
}
