/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import java.util.Objects;
import java.util.Optional;

/**
 * An error in the source code after which the compiler cannot go on. {@link AbstractCompiler} catches it and reports it as a
 * {@link CompilerMessage}.
 */
public class CompileException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    private final transient SourceCodePosition position;

    /**
     * Creates an exception without a position.
     *
     * @param message message for the user
     */
    public CompileException(String message) {
        this(message, null, null);
    }

    /**
     * Creates an exception.
     *
     * @param message  message for the user
     * @param position position in the source code, or null if there is none
     */
    public CompileException(String message, SourceCodePosition position) {
        this(message, position, null);
    }

    /**
     * Creates an exception with a cause.
     *
     * @param message  message for the user
     * @param position position in the source code, or null if there is none
     * @param cause    cause
     */
    public CompileException(String message, SourceCodePosition position, Throwable cause) {
        super(Objects.requireNonNull(message), cause);
        this.position = position;
    }

    /**
     * Returns the position in the source code.
     *
     * @return position, or empty if there is none
     */
    public Optional<SourceCodePosition> getPosition() {
        return Optional.ofNullable(position);
    }
}
