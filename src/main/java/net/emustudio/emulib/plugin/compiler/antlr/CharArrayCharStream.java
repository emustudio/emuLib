/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler.antlr;

import net.jcip.annotations.NotThreadSafe;
import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.IntStream;
import org.antlr.v4.runtime.misc.Interval;

import java.util.Objects;

/**
 * Input of an ANTLR lexer which reads a part of an array without copying it.
 * <p>
 * Streams of ANTLR count code points. This one counts {@code char}s, so offsets of tokens are indexes in the array.
 */
@NotThreadSafe
final class CharArrayCharStream implements CharStream {
    private final char[] text;
    private final int offset;
    private final int length;
    private int index;

    CharArrayCharStream(char[] text, int offset, int length) {
        Objects.checkFromIndexSize(offset, length, text.length);
        this.text = text;
        this.offset = offset;
        this.length = length;
    }

    @Override
    public String getText(Interval interval) {
        int last = Math.min(interval.b, length - 1);
        return interval.a > last ? "" : new String(text, offset + interval.a, last - interval.a + 1);
    }

    @Override
    public void consume() {
        if (index >= length) {
            throw new IllegalStateException("cannot consume EOF");
        }
        index++;
    }

    @Override
    public int LA(int i) {
        if (i == 0) {
            return 0; // undefined by the contract
        }
        int position = i > 0 ? index + i - 1 : index + i;
        return position < 0 || position >= length ? IntStream.EOF : text[offset + position];
    }

    @Override
    public int mark() {
        return -1; // the whole text is always available
    }

    @Override
    public void release(int marker) {
    }

    @Override
    public int index() {
        return index;
    }

    @Override
    public void seek(int index) {
        this.index = Math.min(index, length);
    }

    @Override
    public int size() {
        return length;
    }

    @Override
    public String getSourceName() {
        return IntStream.UNKNOWN_SOURCE_NAME;
    }
}
