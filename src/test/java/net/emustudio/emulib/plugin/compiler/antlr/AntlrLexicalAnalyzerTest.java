/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler.antlr;

import net.emustudio.emulib.plugin.compiler.Token;
import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.CommonToken;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.TokenFactory;
import org.antlr.v4.runtime.misc.Interval;
import org.easymock.Capture;
import org.junit.After;
import org.junit.Test;

import static org.easymock.EasyMock.anyObject;
import static org.easymock.EasyMock.capture;
import static org.easymock.EasyMock.createMock;
import static org.easymock.EasyMock.expect;
import static org.easymock.EasyMock.replay;
import static org.easymock.EasyMock.verify;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class AntlrLexicalAnalyzerTest {
    private static final int ANTLR_IDENTIFIER = 1;
    private static final int ANTLR_OPERATOR = 2;

    private final Lexer lexer = createMock(Lexer.class);

    @After
    public void verifyLexer() {
        verify(lexer);
    }

    @Test
    public void testNextMapsTokenTypeAndPreservesOffsetAndText() {
        CommonToken antlrToken = new CommonToken(ANTLR_OPERATOR, "+");
        antlrToken.setStartIndex(5);
        expect(lexer.nextToken()).andReturn(antlrToken);
        AntlrLexicalAnalyzer analyzer = createAnalyzer(null);

        Token token = analyzer.next();

        assertEquals(Token.OPERATOR, token.getType());
        assertEquals(5, token.getOffset());
        assertEquals("+", token.getText());
    }

    @Test
    public void testNextMapsAntlrEof() {
        expect(lexer.nextToken()).andReturn(new CommonToken(org.antlr.v4.runtime.Token.EOF, ""));
        AntlrLexicalAnalyzer analyzer = createAnalyzer(null);

        assertEquals(Token.EOF, analyzer.next().getType());
    }

    @Test
    public void testHasNextTracksLexerEof() {
        AntlrLexicalAnalyzer analyzer = createAnalyzer(null);

        assertTrue(analyzer.hasNext());
        lexer._hitEOF = true;
        assertFalse(analyzer.hasNext());
    }

    @Test
    public void testResetPassesOnlyRequestedSliceToLexer() {
        Capture<CharStream> input = Capture.newInstance();
        lexer.setInputStream(capture(input));
        AntlrLexicalAnalyzer analyzer = createAnalyzer(null);

        analyzer.reset("before label after".toCharArray(), 7, 5);

        CharStream stream = input.getValue();
        assertEquals(0, stream.index());
        assertEquals(5, stream.size());
        assertEquals("label", stream.getText(Interval.of(0, 4)));
    }

    @Test
    public void testLineCommentHasOpeningDelimiterOnly() {
        AntlrLexicalAnalyzer analyzer = createAnalyzer(";");

        assertArrayEquals(new String[]{";", null}, analyzer.getLineCommentStartAndEnd());
    }

    @Test
    public void testLineCommentCanBeUnsupported() {
        AntlrLexicalAnalyzer analyzer = createAnalyzer(null);

        assertNull(analyzer.getLineCommentStartAndEnd());
    }

    private AntlrLexicalAnalyzer createAnalyzer(String lineCommentStart) {
        lexer.setTokenFactory(anyObject(TokenFactory.class));
        replay(lexer);
        int[] tokenMap = new int[ANTLR_OPERATOR + 1];
        tokenMap[ANTLR_IDENTIFIER] = Token.IDENTIFIER;
        tokenMap[ANTLR_OPERATOR] = Token.OPERATOR;
        return new AntlrLexicalAnalyzer(lexer, tokenMap, lineCommentStart);
    }
}
