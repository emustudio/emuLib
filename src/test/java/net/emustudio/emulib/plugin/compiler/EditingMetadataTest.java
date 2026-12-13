/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class EditingMetadataTest {
    @Test
    public void analysisKeepsTokensFromEarlierInput() {
        LexicalAnalyzer lexer = new LexicalAnalyzer() {
            private Token pending;

            @Override
            public Token next() {
                Token token = pending;
                pending = null;
                return token;
            }

            @Override
            public boolean hasNext() {
                return pending != null;
            }

            @Override
            public void reset(char[] input, int offset, int length) {
                pending = new Token(Token.IDENTIFIER, 0, new String(input, offset, length));
            }
        };
        List<Token> snapshot = lexer.analyze("first");
        List<Token> nextSnapshot = lexer.analyze("second");

        assertEquals("first", snapshot.get(0).getText());
        assertEquals("second", nextSnapshot.get(0).getText());
        assertNull(lexer.getLineCommentStartAndEnd());
    }
}
