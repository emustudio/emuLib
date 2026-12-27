/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application.debugging;

import net.jcip.annotations.Immutable;

/**
 * Type of a value in expressions: an unsigned number with a given number of bits, or a text.
 *
 * @param <T> Java type of the value
 */
@Immutable
public final class ValueType<T> {
    /**
     * A text.
     */
    public static final ValueType<String> TEXT = new ValueType<>(0);

    private final int bits;

    private ValueType(int bits) {
        this.bits = bits;
    }

    /**
     * Returns the type of numbers.
     *
     * @param bits number of bits, from 1 to 64
     * @return type
     * @throws IllegalArgumentException if the number of bits is out of range
     */
    public static ValueType<Long> number(int bits) {
        if (bits < 1 || bits > 64) {
            throw new IllegalArgumentException("Number of bits must be from 1 to 64, but it is " + bits);
        }
        return new ValueType<>(bits);
    }

    /**
     * Tells whether this is the type of numbers.
     *
     * @return true for numbers, false for texts
     */
    public boolean isNumber() {
        return bits > 0;
    }

    /**
     * Returns the width of numbers.
     *
     * @return number of bits; 0 for texts
     */
    public int getBits() {
        return bits;
    }

    /**
     * Drops the bits which do not fit into a number of this type.
     *
     * @param value value
     * @return value with zeros in higher bits
     * @throws IllegalStateException if this is not the type of numbers
     */
    public long truncate(long value) {
        if (!isNumber()) {
            throw new IllegalStateException("Text cannot be truncated to a number of bits");
        }
        return value & (-1L >>> (64 - bits));
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ValueType && ((ValueType<?>) o).bits == bits;
    }

    @Override
    public int hashCode() {
        return bits;
    }

    @Override
    public String toString() {
        return isNumber() ? "number(" + bits + ")" : "text";
    }
}
