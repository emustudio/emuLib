/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler.antlr;

import net.emustudio.emulib.plugin.compiler.CompilerMessage;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.LexerInterpreter;
import org.antlr.v4.runtime.ParserInterpreter;
import org.antlr.v4.tool.Grammar;
import org.junit.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class SyntaxErrorListenerTest {
    private static final String GRAMMAR = "grammar Test;\n"
            + "start : line* EOF;\n"
            + "line : ID '=' NUMBER NEWLINE;\n"
            + "ID : [a-z]+;\n"
            + "NUMBER : [0-9]+;\n"
            + "NEWLINE : '\\n';\n"
            + "WS : ' ' -> skip;\n";

    @Test
    public void testValidSource() throws Exception {
        assertEquals(List.of(), parse("a = 1\nb = 2\n"));
    }

    @Test
    public void testOneRunReportsSeveralSyntaxErrors() throws Exception {
        List<CompilerMessage> messages = parse("a = \nb = 2\nc 3\nd = 4\n = 5\n");

        assertTrue(messages.stream().allMatch(message -> message.getType() == CompilerMessage.Type.ERROR));
        assertEquals(List.of("program.asm:1:5", "program.asm:3:3", "program.asm:5:2"), positions(messages));
        assertTrue(messages.get(0).getText(), messages.get(0).getText().contains("NUMBER"));
    }

    @Test
    public void testLexerAndParserReportToTheSameListener() throws Exception {
        assertEquals(List.of("program.asm:1:1", "program.asm:2:3"), positions(parse("#a = 1\nb 2\n")));
    }

    private static List<CompilerMessage> parse(String text) throws Exception {
        List<CompilerMessage> messages = new ArrayList<>();
        SyntaxErrorListener listener = new SyntaxErrorListener(Path.of("src", "program.asm"), messages::add);

        Grammar grammar = new Grammar(GRAMMAR);
        LexerInterpreter lexer = grammar.createLexerInterpreter(CharStreams.fromString(text));
        lexer.removeErrorListeners();
        lexer.addErrorListener(listener);
        ParserInterpreter parser = grammar.createParserInterpreter(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(listener);
        parser.parse(grammar.getRule("start").index);
        return messages;
    }

    private static List<String> positions(List<CompilerMessage> messages) {
        return messages.stream().map(message -> message.getPosition().orElseThrow().toString()).sorted()
                .collect(Collectors.toList());
    }
}
