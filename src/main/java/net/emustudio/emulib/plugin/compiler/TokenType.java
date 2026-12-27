/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

/**
 * What a token means. The editor chooses a color by it.
 */
public enum TokenType {
    /**
     * Reserved word, such as an instruction.
     */
    RESERVED,
    /**
     * Directive of the compiler, such as {@code org} or {@code macro}.
     */
    PREPROCESSOR,
    /**
     * Register of the CPU.
     */
    REGISTER,
    /**
     * Separator, such as a comma or a parenthesis.
     */
    SEPARATOR,
    /**
     * Operator, such as {@code +}.
     */
    OPERATOR,
    /**
     * Comment.
     */
    COMMENT,
    /**
     * Number, character or string.
     */
    LITERAL,
    /**
     * Name of a variable, a macro, or something else.
     */
    IDENTIFIER,
    /**
     * Declaration of a label.
     */
    LABEL,
    /**
     * Path of an included file, which can be in quotes. The editor opens it relative to the edited file.
     */
    INCLUDE_PATH,
    /**
     * Spaces, tabs and ends of lines.
     */
    WHITESPACE,
    /**
     * Text which does not belong to the language.
     */
    ERROR,
    /**
     * End of the source code.
     */
    EOF
}
