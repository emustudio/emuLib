/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import javax.annotation.concurrent.NotThreadSafe;

import java.util.ArrayList;
import java.util.List;

/**
 * Lexical analyzer.
 * <p>
 * It is not meant to be thread-safe.
 * Before using, make sure the lexer is reset.
 */
@SuppressWarnings("unused")
@NotThreadSafe
public interface LexicalAnalyzer {

    /**
     * Parse next token.
     *
     * @return next token, or Token.EOF if no token is available on the input
     */
    Token next();

    /**
     * Determines if a next token is available on the input at the current lexer position.
     *
     * @return true if the lexer has a next token to be parsed
     */
    boolean hasNext();

    /**
     * Reset this lexical analyzer with new input.
     *
     * @param array  new program source code
     * @param offset the index of the first character to read
     * @param length length of how much to read
     */
    void reset(char[] array, int offset, int length);

    /**
     * Line comment opening and optional closing text, or null if unsupported.
     */
    default String[] getLineCommentStartAndEnd() {
        return null;
    }

    /**
     * Analyze an entire source snapshot and return immutable tokens.
     * Implementations may mark declarations and include paths for source navigation.
     */
    default List<Token> analyze(String source) {
        char[] array = source.toCharArray();
        reset(array, 0, array.length);
        List<Token> result = new ArrayList<>();
        while (hasNext()) {
            Token token = next();
            result.add(new SourceToken(token.getType(), token.getOffset(), token.getText(), token.getSymbolName(),
                    token.getReferencedFile()));
        }
        return List.copyOf(result);
    }

}
