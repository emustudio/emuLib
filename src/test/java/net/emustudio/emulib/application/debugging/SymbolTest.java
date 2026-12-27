/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application.debugging;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class SymbolTest {

    private static Symbol.Arguments arguments(Object... values) {
        return new Symbol.Arguments() {
            @Override
            public long number(int index) {
                return ((Number) values[index]).longValue();
            }

            @Override
            public String text(int index) {
                return (String) values[index];
            }
        };
    }

    @Test
    public void testNumberValueReadsCurrentState() {
        int[] register = {0x1234};
        Symbol<Long> hl = Symbol.value("hl", "HL register pair", ValueType.number(16), () -> register[0]);

        assertEquals(0x1234, hl.getNumber());
        register[0] = 0x4321;
        assertEquals(0x4321, hl.getNumber());
        assertFalse(hl.isFunction());
        assertTrue(hl.getParameters().isEmpty());
    }

    @Test
    public void testNumberIsTruncatedToTypeWidth() {
        byte negative = (byte) 0xFE;
        assertEquals(0xFE, Symbol.value("a", "", ValueType.number(8), () -> negative).getNumber());
        assertEquals(1, Symbol.value("z", "", ValueType.number(1), () -> 3).getNumber());
        assertEquals(-1L, Symbol.value("q", "", ValueType.number(64), () -> -1L).getNumber());
    }

    @Test
    public void testTextValue() {
        Symbol<String> symbol = Symbol.value("tape_name", "Name", ValueType.TEXT, () -> "input");
        assertEquals("input", symbol.getText());
        assertThrows(IllegalStateException.class, symbol::getNumber);
    }

    @Test
    public void testNumberFunctionGetsArguments() {
        byte[] memory = {1, 2, (byte) 0x80};
        Symbol<Long> mem = Symbol.function(
            "mem", "Byte at address", ValueType.number(8), List.of(ValueType.number(16)), args -> memory[(int) args.number(0)]
        );

        assertTrue(mem.isFunction());
        assertEquals(List.of(ValueType.number(16)), mem.getParameters());
        assertEquals(0x80, mem.getNumber(arguments(2)));
        assertThrows(IllegalStateException.class, () -> mem.getText(arguments(2)));
    }

    @Test
    public void testTextFunctionGetsArguments() {
        Symbol<String> symbol = Symbol.function(
            "repeat", "", ValueType.TEXT, List.of(ValueType.TEXT, ValueType.number(8)),
            args -> args.text(0).repeat((int) args.number(1))
        );
        assertEquals("ababab", symbol.getText(arguments("ab", 3)));
    }

    @Test
    public void testFunctionWithoutParametersIsNotValue() {
        Symbol<Long> symbol = Symbol.function("rnd", "", ValueType.number(8), List.of(), args -> 5);
        assertTrue(symbol.isFunction());
        assertEquals(5, symbol.getNumber());
    }

    @Test
    public void testValidNames() {
        for (String name : List.of("a", "hl", "int_mode", "r15", "x_")) {
            assertEquals(name, Symbol.value(name, "", ValueType.number(8), () -> 0).getName());
        }
    }

    @Test
    public void testInvalidNames() {
        for (String name : List.of("", "HL", "intMode", "1a", "_a", "a-b", "a b", "č", "a\n")) {
            assertThrows(
                name, IllegalArgumentException.class, () -> Symbol.value(name, "", ValueType.number(8), () -> 0)
            );
        }
    }

    @Test
    public void testParametersAreCopied() {
        java.util.ArrayList<ValueType<?>> parameters = new java.util.ArrayList<>(List.of(ValueType.TEXT));
        Symbol<Long> symbol = Symbol.function("f", "", ValueType.number(8), parameters, args -> 0);
        parameters.clear();
        assertEquals(1, symbol.getParameters().size());
        assertThrows(UnsupportedOperationException.class, () -> symbol.getParameters().clear());
    }
}
