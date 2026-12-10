/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

/**
 * A failed build, optionally associated with a source position.
 */
public class CompileException extends RuntimeException {
    public final SourceCodePosition position;

    public CompileException(String message) {
        this(null, message);
    }

    /**
     * @param position source position, or null
     * @param message  error message
     */
    public CompileException(SourceCodePosition position, String message) {
        this(position, message, null);
    }

    /**
     * @param position source position, or null
     * @param message  error message
     * @param cause    the cause
     */
    public CompileException(SourceCodePosition position, String message, Throwable cause) {
        super(message, cause);
        this.position = position;
    }
}
