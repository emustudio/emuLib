/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler.antlr;

import org.antlr.v4.runtime.IntStream;
import org.antlr.v4.runtime.misc.Interval;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class CharArrayCharStreamTest {
    private final CharArrayCharStream stream = new CharArrayCharStream("xxabcyy".toCharArray(), 2, 3);

    @Test
    public void testLookAheadStaysInThePart() {
        assertEquals('a', stream.LA(1));
        assertEquals('c', stream.LA(3));
        assertEquals(IntStream.EOF, stream.LA(4));
        assertEquals(IntStream.EOF, stream.LA(-1));

        stream.consume();
        assertEquals(1, stream.index());
        assertEquals('b', stream.LA(1));
        assertEquals('a', stream.LA(-1));
    }

    @Test
    public void testConsumeAtTheEnd() {
        stream.seek(100);

        assertEquals(3, stream.index());
        assertThrows(IllegalStateException.class, stream::consume);
    }

    @Test
    public void testGetText() {
        assertEquals("ab", stream.getText(Interval.of(0, 1)));
        assertEquals("bc", stream.getText(Interval.of(1, 100)));
        assertEquals("", stream.getText(Interval.of(3, 3)));
    }

    @Test
    public void testInvalidPart() {
        assertThrows(IndexOutOfBoundsException.class, () -> new CharArrayCharStream(new char[2], 1, 2));
    }
}
