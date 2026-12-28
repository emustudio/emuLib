/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import org.junit.Test;

import java.nio.file.Path;
import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;

public class SourceCodePositionTest {
    private final SourceCodePosition position = new SourceCodePosition(Path.of("src", "program.asm"), 3, 0);

    @Test
    public void testToStringIsForUsers() {
        assertEquals("program.asm:3:1", position.toString());
        assertEquals("program.asm:3:1: Unknown symbol",
                new CompilerMessage(CompilerMessage.Type.ERROR, "Unknown symbol", position).toString());
        CompilerMessage message = new CompilerMessage(CompilerMessage.Type.INFO, "Done", null);
        assertEquals("Done", message.toString());
        assertEquals(Optional.empty(), message.getPosition());
    }

    @Test
    public void testEquality() {
        SourceCodePosition same = new SourceCodePosition(Path.of("src", "program.asm"), 3, 0);

        assertEquals(position, same);
        assertEquals(position.hashCode(), same.hashCode());
        assertNotEquals(position, new SourceCodePosition(Path.of("src", "program.asm"), 3, 1));
        assertNotEquals(position, new SourceCodePosition(Path.of("src", "program.asm"), 4, 0));
        assertNotEquals(position, new SourceCodePosition(Path.of("program.asm"), 3, 0));

        CompilerMessage message = new CompilerMessage(CompilerMessage.Type.ERROR, "Unknown symbol", position);
        CompilerMessage sameMessage = new CompilerMessage(CompilerMessage.Type.ERROR, "Unknown symbol", same);
        assertEquals(message, sameMessage);
        assertEquals(message.hashCode(), sameMessage.hashCode());
        assertNotEquals(message, new CompilerMessage(CompilerMessage.Type.WARNING, "Unknown symbol", position));
        assertNotEquals(message, new CompilerMessage(CompilerMessage.Type.ERROR, "Unknown symbol", null));
    }

    @Test
    public void testInvalidPosition() {
        assertThrows(IllegalArgumentException.class, () -> new SourceCodePosition(Path.of("a"), 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new SourceCodePosition(Path.of("a"), 1, -1));
    }
}
