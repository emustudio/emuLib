/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler.antlr;

import net.emustudio.emulib.plugin.compiler.CompilerMessage;
import net.emustudio.emulib.plugin.compiler.SourceCodePosition;
import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;

import java.nio.file.Path;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Reports every syntax error found by an ANTLR lexer or parser. The parser goes on after an error, so the user sees all of
 * them at once:
 * <pre>{@code
 * SyntaxErrorListener errors = new SyntaxErrorListener(source, this::report);
 * lexer.removeErrorListeners();
 * lexer.addErrorListener(errors);
 * parser.removeErrorListeners();
 * parser.addErrorListener(errors);
 *
 * ParseTree tree = parser.start();
 * if (hasErrors()) {
 *     return;         // the tree is not complete
 * }
 * }</pre>
 */
public final class SyntaxErrorListener extends BaseErrorListener {
    private final Path file;
    private final Consumer<CompilerMessage> messages;

    /**
     * Creates a listener.
     *
     * @param file     source file which is parsed
     * @param messages receiver of errors
     */
    public SyntaxErrorListener(Path file, Consumer<CompilerMessage> messages) {
        this.file = Objects.requireNonNull(file);
        this.messages = Objects.requireNonNull(messages);
    }

    @Override
    public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line, int charPositionInLine,
                            String msg, RecognitionException e) {
        SourceCodePosition position = new SourceCodePosition(file, line, charPositionInLine);
        messages.accept(new CompilerMessage(CompilerMessage.Type.ERROR, msg, position));
    }
}
