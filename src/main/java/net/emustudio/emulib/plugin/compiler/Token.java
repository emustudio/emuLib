/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import javax.annotation.concurrent.Immutable;
import java.util.Objects;

/**
 * Immutable lexical token.
 */
@Immutable
@SuppressWarnings("unused")
public class Token {

    /**
     * Token is a reserved word.
     */
    public static final int RESERVED = 0x100;

    /**
     * Token is a preprocessor keyword.
     */
    public static final int PREPROCESSOR = 0x200;

    /**
     * Token is a CPU register.
     */
    public static final int REGISTER = 0x300;

    /**
     * Token is a separator (e.g. ' ', tab, '\n', ...).
     */
    public static final int SEPARATOR = 0x400;

    /**
     * Token is a operator (e.g. +, -, *, /, ...).
     */
    public static final int OPERATOR = 0x500;

    /**
     * Token is a comment. Most assemblers used semicolon (";") as start of a comment.
     */
    public static final int COMMENT = 0x600;

    /**
     * Token is a literal (e.g. number, string, char, ...).
     */
    public static final int LITERAL = 0x700;

    /**
     * Token is an identifier (e.g. name of variable, name of macro...).
     */
    public static final int IDENTIFIER = 0x800;

    /**
     * Token marks a label or another declaration, such as a constant or macro name.
     */
    public static final int LABEL = 0x900;

    /**
     * Opening and closing tokens of a foldable source block.
     */
    public static final int BLOCK_START = 0xA00;
    public static final int BLOCK_END = 0xB00;

    /**
     * Token is a whitespace
     */
    public static final int WHITESPACE = 0x1000;

    /**
     * Token is of unknown type.
     */
    public static final int ERROR = 1;

    /**
     * Token represents end-of-file. This token should be the last found token.
     */
    public static final int EOF = 0;

    private final int type;
    private final int offset;
    private final String text;

    public Token(int type, int offset, String text) {
        this.type = type;
        this.offset = offset;
        this.text = Objects.requireNonNull(text);
    }

    /**
     * Get token type.
     * <p>
     * The token type is one of the constants in this class.
     *
     * @return type of the token
     */
    public int getType() {
        return type;
    }

    /**
     * Get 0-based starting offset in UTF-16 code units (Java String indices).
     *
     * @return starting offset of the token in the source code
     */
    public int getOffset() {
        return offset;
    }

    /**
     * Get token value.
     *
     * @return token value
     */
    public String getText() {
        return text;
    }
}

