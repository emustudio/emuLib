/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.jcip.annotations.Immutable;

import java.util.Objects;
import java.util.Optional;

/**
 * A message of the compiler for the user.
 */
@Immutable
public final class CompilerMessage {

    /**
     * How serious a message is.
     */
    public enum Type {
        /**
         * The source code cannot be compiled.
         */
        ERROR,
        /**
         * The source code can be compiled, but the user should check it.
         */
        WARNING,
        /**
         * Everything else.
         */
        INFO
    }

    private final Type type;
    private final String text;
    private final SourceCodePosition position;

    /**
     * Creates a message.
     *
     * @param type     type
     * @param text     text
     * @param position position in the source code, or null if the message does not have any
     */
    public CompilerMessage(Type type, String text, SourceCodePosition position) {
        this.type = Objects.requireNonNull(type);
        this.text = Objects.requireNonNull(text);
        this.position = position;
    }

    /**
     * Returns the type.
     *
     * @return type
     */
    public Type getType() {
        return type;
    }

    /**
     * Returns the text without the position.
     *
     * @return text
     */
    public String getText() {
        return text;
    }

    /**
     * Returns the position in the source code.
     *
     * @return position, or empty if the message does not have any
     */
    public Optional<SourceCodePosition> getPosition() {
        return Optional.ofNullable(position);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof CompilerMessage)) return false;
        CompilerMessage that = (CompilerMessage) o;
        return type == that.type && text.equals(that.text) && Objects.equals(position, that.position);
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, text, position);
    }

    /**
     * Returns the message for the user.
     *
     * @return for example {@code program.asm:3:1: Unknown instruction}
     */
    @Override
    public String toString() {
        return position == null ? text : position + ": " + text;
    }
}
