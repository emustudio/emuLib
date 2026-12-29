/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application.debugging;

import net.jcip.annotations.Immutable;

/**
 * Type of a value in expressions: an unsigned or signed number with a given number of bits, or a text.
 *
 * @param <T> Java type of the value
 */
@Immutable
public final class ValueType<T> {
    /**
     * A text.
     */
    public static final ValueType<String> TEXT = new ValueType<>(0, false);

    private final int bits;
    private final boolean signed;

    private ValueType(int bits, boolean signed) {
        this.bits = bits;
        this.signed = signed;
    }

    /**
     * Returns the type of unsigned numbers.
     *
     * @param bits number of bits, from 1 to 64
     * @return type
     * @throws IllegalArgumentException if the number of bits is out of range
     */
    public static ValueType<Long> number(int bits) {
        return new ValueType<>(check(bits), false);
    }

    /**
     * Returns the type of signed numbers in two's complement. Use it if the computer works with negative numbers in the
     * first place, so {@code acc < 0} can be true. Registers of common CPUs are unsigned.
     *
     * @param bits number of bits, from 1 to 64
     * @return type
     * @throws IllegalArgumentException if the number of bits is out of range
     */
    public static ValueType<Long> signed(int bits) {
        return new ValueType<>(check(bits), true);
    }

    private static int check(int bits) {
        if (bits < 1 || bits > 64) {
            throw new IllegalArgumentException("Number of bits must be from 1 to 64, but it is " + bits);
        }
        return bits;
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
     * Tells whether this is the type of signed numbers.
     *
     * @return true for signed numbers, false for unsigned numbers and texts
     */
    public boolean isSigned() {
        return signed;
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
     * @return value with zeros in higher bits; higher bits of a signed number are copies of its sign
     * @throws IllegalStateException if this is not the type of numbers
     */
    public long truncate(long value) {
        if (!isNumber()) {
            throw new IllegalStateException("Text cannot be truncated to a number of bits");
        }
        int unused = 64 - bits;
        return signed ? (value << unused) >> unused : (value << unused) >>> unused;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ValueType && ((ValueType<?>) o).bits == bits && ((ValueType<?>) o).signed == signed;
    }

    @Override
    public int hashCode() {
        return bits;
    }

    @Override
    public String toString() {
        return isNumber() ? (signed ? "signed(" : "number(") + bits + ")" : "text";
    }
}
