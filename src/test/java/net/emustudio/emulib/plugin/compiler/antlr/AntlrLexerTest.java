/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler.antlr;

import net.emustudio.emulib.plugin.compiler.LexicalAnalyzer;
import net.emustudio.emulib.plugin.compiler.Token;
import net.emustudio.emulib.plugin.compiler.TokenType;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.tool.LexerGrammar;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;

public class AntlrLexerTest {
    private LexicalAnalyzer lexer;

    @Before
    public void setUp() throws Exception {
        LexerGrammar grammar = new LexerGrammar("lexer grammar Test;\n"
                + "INCLUDE : 'include' -> pushMode(PATH);\n"
                + "ID : [a-z]+;\n"
                + "NUMBER : [0-9]+;\n"
                + "COMMENT : ';' ~[\\n]*;\n"
                + "TEXT : '\"' ~[\"\\n]* '\"';\n"
                + "WS : [ \\n]+;\n"
                + "END : '}}' -> popMode;\n"
                + "UNKNOWN : .;\n"
                + "mode PATH;\n"
                + "PATH_WS : [ ]+;\n"
                + "FILE : '\"' ~[\"\\n]* '\"' -> popMode;\n");
        lexer = new AntlrLexer(grammar.createLexerInterpreter(CharStreams.fromString("")), Map.of(
                grammar.getTokenType("INCLUDE"), TokenType.PREPROCESSOR,
                grammar.getTokenType("ID"), TokenType.IDENTIFIER,
                grammar.getTokenType("NUMBER"), TokenType.LITERAL,
                grammar.getTokenType("TEXT"), TokenType.LITERAL,
                grammar.getTokenType("COMMENT"), TokenType.COMMENT,
                grammar.getTokenType("WS"), TokenType.WHITESPACE,
                grammar.getTokenType("PATH_WS"), TokenType.WHITESPACE,
                grammar.getTokenType("FILE"), TokenType.INCLUDE_PATH));
    }

    @Test
    public void testTokens() {
        lexer.reset("ab 12 ;c");

        assertEquals(List.of("IDENTIFIER@0: ab", "WHITESPACE@2:  ", "LITERAL@3: 12", "WHITESPACE@5:  ", "COMMENT@6: ;c"),
                readAll());
    }

    @Test
    public void testUnmappedTokenIsError() {
        lexer.reset("a#");

        assertEquals(List.of("IDENTIFIER@0: a", "ERROR@1: #"), readAll());
    }

    @Test
    public void testIncludedFile() {
        lexer.reset("include \"a.inc\" \"text\"");

        assertEquals(List.of("PREPROCESSOR@0: include", "WHITESPACE@7:  ", "INCLUDE_PATH@8: \"a.inc\"",
                "WHITESPACE@15:  ", "LITERAL@16: \"text\""), readAll());
    }

    @Test
    public void testEndOfModeWhichDidNotBeginIsError() {
        lexer.reset("a}}b");

        assertEquals(List.of("IDENTIFIER@0: a", "ERROR@1: }}", "IDENTIFIER@3: b"), readAll());
    }

    @Test
    public void testResetStartsInDefaultMode() {
        lexer.reset("include");
        readAll();
        lexer.reset("a");

        assertEquals(List.of("IDENTIFIER@0: a"), readAll());
    }

    @Test
    public void testOffsetsAreRelativeToThePartOfText() {
        lexer.reset("12 abc 34".toCharArray(), 3, 3);

        assertEquals(List.of("IDENTIFIER@0: abc"), readAll());
    }

    @Test
    public void testOffsetsAreCharIndexesAlsoAfterEmoji() {
        String emoji = "\uD83D\uDE00";
        lexer.reset(";" + emoji + "\nab");

        assertEquals(List.of("COMMENT@0: ;" + emoji, "WHITESPACE@3: \n", "IDENTIFIER@4: ab"), readAll());
    }

    @Test
    public void testEofIsReturnedForever() {
        assertEquals(TokenType.EOF, lexer.next().getType());

        lexer.reset("ab");
        lexer.next();

        for (int i = 0; i < 3; i++) {
            Token token = lexer.next();
            assertEquals(TokenType.EOF, token.getType());
            assertEquals(2, token.getOffset());
            assertEquals("", token.getText());
        }
    }

    private List<String> readAll() {
        List<String> tokens = new ArrayList<>();
        for (Token token = lexer.next(); token.getType() != TokenType.EOF; token = lexer.next()) {
            tokens.add(token.toString());
        }
        return tokens;
    }
}
