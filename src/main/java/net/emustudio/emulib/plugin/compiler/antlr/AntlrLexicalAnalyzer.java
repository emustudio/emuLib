/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler.antlr;

import net.emustudio.emulib.plugin.compiler.LexicalAnalyzer;
import net.emustudio.emulib.plugin.compiler.Token;
import org.antlr.v4.runtime.CommonTokenFactory;
import org.antlr.v4.runtime.Lexer;

import javax.annotation.concurrent.NotThreadSafe;
import java.util.Objects;

/**
 * Lexical analyzer backed by ANTLR lexer. ANTLR token types are mapped to emuLib {@link Token} types.
 */
@NotThreadSafe
public class AntlrLexicalAnalyzer implements LexicalAnalyzer {
    protected final Lexer lexer;
    private final int[] tokenMap;
    private final String lineCommentStart;

    /**
     * @param lexer            ANTLR lexer
     * @param tokenMap         mapping from ANTLR token type (index) to {@link Token} type
     * @param lineCommentStart line comment opening text, or null if unsupported
     */
    public AntlrLexicalAnalyzer(Lexer lexer, int[] tokenMap, String lineCommentStart) {
        this.lexer = Objects.requireNonNull(lexer);
        this.tokenMap = Objects.requireNonNull(tokenMap);
        this.lineCommentStart = lineCommentStart;
        lexer.setTokenFactory(new CommonTokenFactory(true));
    }

    @Override
    public String[] getLineCommentStartAndEnd() {
        return lineCommentStart == null ? null : new String[]{lineCommentStart, null};
    }

    @Override
    public Token next() {
        org.antlr.v4.runtime.Token token = lexer.nextToken();
        int type = token.getType();
        return new Token(type == org.antlr.v4.runtime.Token.EOF ? Token.EOF : tokenMap[type],
                token.getStartIndex(), token.getText());
    }

    @Override
    public boolean hasNext() {
        return !lexer._hitEOF;
    }

    @Override
    public void reset(char[] array, int offset, int length) {
        lexer.setInputStream(new CharArrayCharStream(array, offset, length));
    }
}
