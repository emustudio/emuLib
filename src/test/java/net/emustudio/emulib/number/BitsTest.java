/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.number;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class BitsTest {

    @Test
    public void testAbsolutePositiveIsKept() {
        Bits bits = new Bits(0x1D, 8);
        assertEquals(0x1D, bits.absolute().number);
        assertEquals(0x1D, bits.number);
    }

    @Test
    public void testAbsoluteNegativeSignRemoved() {
        Bits bits = new Bits((byte)0x81, 8);
        assertEquals(127, bits.absolute().number);
        assertEquals((byte) 0x81, bits.number);
    }

    @Test
    public void testAbsoluteUsesBitLengthAsSignBit() {
        assertEquals(2, new Bits(0xFE, 8).absolute().number);
        assertEquals(0x80, new Bits(0x80, 8).absolute().number);
        assertEquals(2, new Bits(0xFFFE, 16).absolute().number);
        assertEquals(0xFE, new Bits(0xFE, 16).absolute().number);
    }

    @Test
    public void testBitReverseWorks() {
        Bits bits = new Bits(0b11000111, 6);
        assertEquals(0b11111000, bits.reverseBits().number);
        assertEquals(0b11000111, bits.number);
    }

    @Test
    public void testShiftLeftWorks() {
        Bits bits = new Bits(0b11000000, 8);
        assertEquals(0b10000000, bits.shiftLeft().number);
        assertEquals(0b11000000, bits.number);
    }

    @Test
    public void testShiftRightWorks() {
        Bits bits = new Bits(0xFFFF, 16);
        assertEquals(0x7FFF, bits.shiftRight().number);
        assertEquals(0xFFFF, bits.number);
    }

    @Test
    public void testReverseBytesWorks() {
        Bits bits = new Bits(0x04030201, 32);
        assertEquals(0x01020304, bits.reverseBytes().number);
        assertEquals(0x04030201, bits.number);
    }

    @Test
    public void testReverseBytesOneByte() {
        Bits bits = new Bits(0xFF, 8);
        assertEquals(0xFF, bits.reverseBytes().number);
        assertEquals(0xFF, bits.number);
    }

    @Test
    public void testAllOperationsSupport32Bits() {
        Bits bits = new Bits(0x80000001, 32);
        assertEquals(2, bits.shiftLeft().number);
        assertEquals(0x40000000, bits.shiftRight().number);
        assertEquals(0x80000001, bits.reverseBits().number);
        assertEquals(0x7FFFFFFF, bits.absolute().number);
    }
}
