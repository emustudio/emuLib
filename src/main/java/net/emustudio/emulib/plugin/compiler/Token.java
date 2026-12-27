/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.jcip.annotations.Immutable;

import java.util.Objects;

/**
 * The smallest part of source code which has a meaning.
 */
@Immutable
public final class Token {
    private final TokenType type;
    private final int offset;
    private final String text;

    /**
     * Creates a token.
     *
     * @param type   type
     * @param offset index of the first {@code char} in the analyzed text
     * @param text   text, which is empty at the end of the source code
     */
    public Token(TokenType type, int offset, String text) {
        this.type = Objects.requireNonNull(type);
        this.offset = offset;
        this.text = Objects.requireNonNull(text);
    }

    /**
     * Returns the type.
     *
     * @return type
     */
    public TokenType getType() {
        return type;
    }

    /**
     * Returns the position in the analyzed text.
     *
     * @return index of the first {@code char}
     */
    public int getOffset() {
        return offset;
    }

    /**
     * Returns the text.
     *
     * @return text exactly as it is in the source code
     */
    public String getText() {
        return text;
    }

    @Override
    public String toString() {
        return type + "@" + offset + ": " + text;
    }
}
