/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.jcip.annotations.NotThreadSafe;

/**
 * Splits source code into tokens. The editor uses it for highlighting. It calls it often, usually for one line at a time, so
 * the analyzer must be fast and must not fail on source code with errors.
 *
 * @see net.emustudio.emulib.plugin.compiler.antlr.AntlrLexer
 */
@NotThreadSafe
public interface LexicalAnalyzer {

    /**
     * Starts the analysis of another text.
     *
     * @param text   array with the text. The caller does not change it before the analysis ends.
     * @param offset index of the first {@code char}. Offsets of tokens are relative to it.
     * @param length number of {@code char}s
     */
    void reset(char[] text, int offset, int length);

    /**
     * Starts the analysis of another text.
     *
     * @param text text
     */
    default void reset(String text) {
        reset(text.toCharArray(), 0, text.length());
    }

    /**
     * Returns the next token.
     *
     * @return next token. After the last one it is always a token of the type {@link TokenType#EOF}.
     */
    Token next();
}
