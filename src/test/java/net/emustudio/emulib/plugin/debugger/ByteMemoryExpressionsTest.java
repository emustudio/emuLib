/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.debugger;

import net.emustudio.emulib.plugin.memory.MemoryContext;
import org.junit.Test;

import static org.easymock.EasyMock.*;
import static org.junit.Assert.*;

public class ByteMemoryExpressionsTest {
    @Test
    public void readsEachWidthAtItsLastValidAddressUsingPeek() {
        MemoryContext<Byte> memory = byteMemory();
        expect(memory.peek(0xFFFC)).andStubReturn((byte) 0xFE);
        expect(memory.peek(0xFFFD)).andStubReturn((byte) 0xDC);
        expect(memory.peek(0xFFFE)).andStubReturn((byte) 0x34);
        expect(memory.peek(0xFFFF)).andStubReturn((byte) 0x12);
        replay(memory);

        assertTrue(compile("mem[0xFFFF] == 0x12", memory).test());
        assertTrue(compile("mem16[0xFFFE] == 0x1234", memory).test());
        assertTrue(compile("MEM16BE[0xFFFE] == 0x3412", memory).test());
        assertTrue(compile("mem32[0xFFFC] == 0x1234DCFE", memory).test());
        assertTrue(compile("mem32be[0xFFFC] == 0xFEDC3412", memory).test());
    }

    @Test
    public void rejectsOutOfBoundsReadsBeforePeeking() {
        MemoryContext<Byte> memory = byteMemory();
        replay(memory);

        for (String expression : new String[] {
                "mem[-1]", "mem[0x10000]", "mem16[0xFFFF]", "mem16be[0xFFFF]",
                "mem32[0xFFFD]", "mem32be[0xFFFD]", "mem32[0x7FFFFFFF]"
        }) {
            Debugging.Expression compiled = compile(expression, memory);
            assertThrows(expression, IllegalArgumentException.class, compiled::display);
        }
    }

    private static Debugging.Expression compile(String source, MemoryContext<Byte> memory) {
        return ExpressionParser.parse(source, name -> null, name -> ByteMemoryExpressions.resolve(
                name, "test CPU", memory, args -> ((Number) args.get(0)).intValue()));
    }

    @SuppressWarnings("unchecked")
    private static MemoryContext<Byte> byteMemory() {
        MemoryContext<Byte> memory = createMock(MemoryContext.class);
        expect(memory.getCellTypeClass()).andStubReturn(Byte.class);
        expect(memory.getSize()).andStubReturn(0x10000);
        return memory;
    }
}
