/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application.debugging;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class ValueTypeTest {

    @Test
    public void testNumber() {
        ValueType<Long> type = ValueType.number(16);
        assertTrue(type.isNumber());
        assertEquals(16, type.getBits());
        assertEquals(type, ValueType.number(16));
        assertNotEquals(type, ValueType.number(8));
    }

    @Test
    public void testText() {
        assertFalse(ValueType.TEXT.isNumber());
        assertEquals(0, ValueType.TEXT.getBits());
        assertThrows(IllegalStateException.class, () -> ValueType.TEXT.truncate(1));
    }

    @Test
    public void testWidthOutOfRange() {
        assertThrows(IllegalArgumentException.class, () -> ValueType.number(0));
        assertThrows(IllegalArgumentException.class, () -> ValueType.number(65));
    }

    @Test
    public void testTruncate() {
        assertEquals(1, ValueType.number(1).truncate(-1));
        assertEquals(0xFFFF, ValueType.number(16).truncate(-1));
        assertEquals(0, ValueType.number(16).truncate(0x10000));
        assertEquals(Long.MAX_VALUE, ValueType.number(63).truncate(-1));
        assertEquals(-1, ValueType.number(64).truncate(-1));
    }

    @Test
    public void testSignedNumberKeepsItsSign() {
        ValueType<Long> type = ValueType.signed(32);
        assertEquals(-1, type.truncate(0xFFFFFFFFL));
        assertEquals(1, type.truncate(0x100000001L));
        assertEquals(Integer.MIN_VALUE, type.truncate(0x80000000L));
        assertNotEquals(type, ValueType.number(32));
    }
}
