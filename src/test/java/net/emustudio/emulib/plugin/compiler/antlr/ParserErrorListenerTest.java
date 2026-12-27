/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler.antlr;

import net.emustudio.emulib.plugin.compiler.CompileException;
import net.emustudio.emulib.plugin.compiler.SourceCodePosition;
import org.junit.Test;

import java.nio.file.Path;
import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

public class ParserErrorListenerTest {

    @Test
    public void testSyntaxErrorThrowsCompileException() {
        try {
            new ParserErrorListener("file.asm").syntaxError(null, null, 3, 7, "bad input", null);
            fail("Expected CompileException");
        } catch (CompileException e) {
            assertEquals(Optional.of(new SourceCodePosition(Path.of("file.asm"), 3, 7)), e.getPosition());
            assertEquals("bad input", e.getMessage());
        }
    }
}
